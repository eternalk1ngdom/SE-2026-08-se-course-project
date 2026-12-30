package com.silveragent.agent.service;

import com.silveragent.agent.dto.*;
import com.silveragent.agent.enums.AgentStage;
import com.silveragent.agent.enums.SensitiveActionType;
import com.silveragent.agent.enums.UserIntent;
import com.silveragent.agent.model.AgentSessionState;
import com.silveragent.appointment.tool.AppointmentQueryTool;
import com.silveragent.appointment.tool.HospitalMatchTool;
import com.silveragent.common.BusinessException;
import com.silveragent.common.ErrorCode;
import com.silveragent.family.tool.FamilyNotifyTool;
import com.silveragent.schedule.tool.ScheduleManageTool;
import com.silveragent.travel.tool.TravelPlanTool;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 复诊事项协同办理确定性状态机编排服务（王骏曦核心模块）
 * 严格落实《需求拆解》全部业务约束：
 * 1. 安全与急诊守卫优先拦截；
 * 2. 口语与数据库不完全匹配时提供候选反问确认；
 * 3. 信息不完整时一次仅追问一个主要问题，严禁虚构结果；
 * 4. 编排 5 大模拟工具并优雅处理无号源、日程冲突、工具失败、中途修改与取消；
 * 5. 关键操作前必须展示 5 项完整要素并获得用户明确确认；
 * 6. 办结后输出含 5 项必显要素的适老化事项卡片。
 */
@Service
@RequiredArgsConstructor
public class AgentOrchestratorService {

    private final SafetyGuardService safetyGuardService;
    private final LlmClientService llmClientService;
    private final HospitalMatchTool hospitalMatchTool;
    private final AppointmentQueryTool appointmentQueryTool;
    private final ScheduleManageTool scheduleManageTool;
    private final TravelPlanTool travelPlanTool;
    private final FamilyNotifyTool familyNotifyTool;

    private final Map<String, AgentSessionState> sessionStore = new ConcurrentHashMap<>();

    public ChatResponse handleChat(ChatRequest request) {
        AgentSessionState session = getOrCreateSession(request.getSessionId(), request.getElderId());
        String userMessage = request.getMessage().trim();

        // 1. 最高优先级：紧急健康状况守卫（立即中止普通预约流程）
        if (safetyGuardService.isEmergency(userMessage)) {
            session.setStage(AgentStage.EMERGENCY_STOPPED);
            session.setPendingConfirmCard(null);
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.EMERGENCY_STOPPED)
                    .replyText(safetyGuardService.buildEmergencyMessage())
                    .quickOptions(List.of("我已联系家人/120"))
                    .emergencyAlert(true)
                    .medicalBoundaryRefused(false)
                    .build();
        }

        // 2. 医疗诊断与用药服务边界守卫（拒答但不中断原有复诊对话）
        if (safetyGuardService.isMedicalBoundaryViolation(userMessage)) {
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(session.getStage() == AgentStage.IDLE ? AgentStage.COLLECTING_INFO : session.getStage())
                    .replyText(safetyGuardService.buildMedicalBoundaryMessage())
                    .quickOptions(List.of("继续办理复诊", "联系人工帮助"))
                    .emergencyAlert(false)
                    .medicalBoundaryRefused(true)
                    .build();
        }

        // 3. 大模型/本地规则语义槽位解析
        NluResult nlu = llmClientService.parseUserMessage(userMessage, session);

        if (nlu.getIntent() == UserIntent.CANCEL_TASK) {
            return cancelTask(CancelTaskRequest.builder()
                    .sessionId(session.getSessionId())
                    .reason("用户在对话中主动取消")
                    .build());
        }

        if (nlu.getIntent() == UserIntent.REQUEST_HUMAN) {
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(session.getStage())
                    .replyText("没关系，您不用着急！您可以拨打银龄便民协助模拟专线 400-800-0808，"
                            + "或者直接联系您的已授权家属（" + familyNotifyTool.getAuthorizedFamilyDisplay(session.getElderId()) + "）帮您操作。"
                            + "如果您想继续，随时可以告诉我下一步。")
                    .quickOptions(List.of("继续办理复诊", "取消整个办理任务"))
                    .build();
        }

        // 4. 若处于“等待用户确认模糊匹配的医院/科室”阶段
        if (session.getStage() == AgentStage.CONFIRMING_ENTITY) {
            ChatResponse entityStep = handleEntityConfirmationTurn(session, userMessage, nlu);
            if (entityStep != null) {
                return entityStep;
            }
        }

        // 5. 若处于“异常后等待用户选择备选时段”阶段（无号源或日程冲突）
        if (!session.getPendingAlternativeSlots().isEmpty()) {
            boolean picked = tryPickAlternativeSlot(session, userMessage, nlu);
            if (picked) {
                return buildPlanAndAskConfirmation(session, request.isSimulateToolFailure());
            }
        }

        // 6. 若用户已在等待二次确认阶段，且在对话中直接表达“取消修改”，退回修改而非静默提交
        if (session.getStage() == AgentStage.PENDING_CONFIRMATION && nlu.getIntent() == UserIntent.CONFIRM_NO) {
            session.setStage(AgentStage.PLAN_GENERATED);
            session.setPendingConfirmCard(null);
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.PLAN_GENERATED)
                    .replyText("好的，我还没有提交预约和发通知。请问您想修改医院、换个日期，还是取消这次办理？")
                    .quickOptions(List.of("我想换个日期", "我想换家医院", "取消整个办理任务"))
                    .taskPlan(session.getTaskPlan())
                    .build();
        }

        // 7. 合并本轮抽取出的槽位（含中途更换医院/日期的动态重置处理）
        mergeExtractedSlots(session, nlu);

        // 8. 当医院和科室都已采集、但尚未与数据库标准名称精确对齐确认时，触发模糊匹配反问确认
        if (session.getRawHospital() != null && session.getRawDept() != null && !session.isEntityConfirmed()) {
            HospitalMatchTool.MatchResult match = hospitalMatchTool.matchHospitalAndDept(
                    session.getRawHospital(), session.getRawDept());
            if (match.isExactMatch()) {
                session.setStandardHospital(match.getStandardHospital());
                session.setStandardDept(match.getStandardDept());
                session.setEntityConfirmed(true);
            } else {
                session.setStage(AgentStage.CONFIRMING_ENTITY);
                session.setPendingCandidates(match.getCandidates());
                session.setCurrentAskingSlot("confirmEntity");
                List<String> options = new ArrayList<>();
                if (match.getCandidates().size() == 1) {
                    String only = match.getCandidates().get(0);
                    options.add("是的，就去" + only);
                    options.add("不是，重新说医院");
                    return ChatResponse.builder()
                            .sessionId(session.getSessionId())
                            .stage(AgentStage.CONFIRMING_ENTITY)
                            .replyText("您刚才提到的医院和科室名称比较口语，为了防止挂错号，请问您要去的是【" + only + "】吗？")
                            .quickOptions(options)
                            .build();
                } else {
                    options.addAll(match.getCandidates().subList(0, Math.min(2, match.getCandidates().size())));
                    options.add("都不是，重新说");
                    return ChatResponse.builder()
                            .sessionId(session.getSessionId())
                            .stage(AgentStage.CONFIRMING_ENTITY)
                            .replyText("我找到了以下相近的医院和科室，请问您要去哪一个？")
                            .quickOptions(options)
                            .build();
                }
            }
        }

        // 9. 严格“一次只问一个主要问题”检查 7 项信息是否齐全（缺失时绝不生成虚假结果）
        ChatResponse nextQuestion = askNextMissingSlotIfAny(session);
        if (nextQuestion != null) {
            return nextQuestion;
        }

        // 10. 全部 7 项信息齐全 -> 编排本地模拟工具并生成计划与二次确认卡片
        return buildPlanAndAskConfirmation(session, request.isSimulateToolFailure());
    }

    /**
     * 明确二次确认接口（硬闸门：必须 confirmed = true 才执行敏感操作）
     */
    public ChatResponse confirmAction(ConfirmActionRequest request) {
        AgentSessionState session = requireSession(request.getSessionId());
        if (session.getStage() != AgentStage.PENDING_CONFIRMATION || session.getPendingConfirmCard() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "当前没有等待您确认的复诊操作");
        }

        if (!request.isConfirmed()) {
            session.setStage(AgentStage.PLAN_GENERATED);
            session.setPendingConfirmCard(null);
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.PLAN_GENERATED)
                    .replyText("已按您的要求暂不提交！您的预约和家属通知都未发出。您可以告诉我需要修改哪一项。")
                    .quickOptions(List.of("换个复诊日期", "换家医院或科室", "取消整个办理任务"))
                    .taskPlan(session.getTaskPlan())
                    .build();
        }

        try {
            // 1. 提交模拟预约
            String bookingNo = appointmentQueryTool.confirmBooking(
                    session.getElderId(),
                    session.getStandardHospital(),
                    session.getStandardDept(),
                    session.getExpectedDate(),
                    session.getSelectedPeriod(),
                    request.isSimulateToolFailure()
            );
            session.setBookingNo(bookingNo);

            // 2. 创建复诊与出发提醒
            String reminderStatus = scheduleManageTool.createReminders(
                    session.getElderId(),
                    session.getStandardHospital(),
                    session.getStandardDept(),
                    session.getExpectedDate(),
                    session.getSelectedPeriod(),
                    session.getSuggestedDepartTime(),
                    Boolean.TRUE.equals(session.getNeedTravelRemind())
            );

            // 3. 按需通知已授权家属（仅在老人确认后才调用）
            String familyStatus;
            if (Boolean.TRUE.equals(session.getNeedNotifyFamily())) {
                familyStatus = familyNotifyTool.sendNotification(
                        session.getElderId(),
                        session.getStandardHospital(),
                        session.getStandardDept(),
                        session.getExpectedDate(),
                        session.getSelectedPeriod(),
                        Boolean.TRUE.equals(session.getNeedAccompany()),
                        true
                );
            } else {
                familyStatus = "您选择暂不通知家属";
            }

            // 4. 生成办结适老化事项卡片（严格包含 5 项必显要素）
            ChatResponse.SummaryCard summaryCard = ChatResponse.SummaryCard.builder()
                    .bookingNo(bookingNo)
                    .visitDateTime(session.getExpectedDate() + " " + session.getSelectedPeriodLabel())
                    .hospitalAndDept(session.getStandardHospital() + " - " + session.getStandardDept())
                    .requiredMaterials(session.getRequiredMaterials())
                    .suggestedDepartTime(session.getSuggestedDepartTime())
                    .familyNotifyStatus(familyStatus)
                    .reminderStatus(reminderStatus)
                    .build();

            session.setSummaryCard(summaryCard);
            session.setPendingConfirmCard(null);
            session.setStage(AgentStage.COMPLETED);

            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.COMPLETED)
                    .replyText("太好了，已经全部为您办妥！请查看下方为您生成的【复诊事项卡片】，重要信息都为您整理好了。")
                    .quickOptions(List.of("修改这次复诊计划", "取消预约", "人工帮助"))
                    .summaryCard(summaryCard)
                    .build();
        } catch (BusinessException ex) {
            if (ex.getErrorCode() == ErrorCode.TOOL_UNAVAILABLE) {
                return ChatResponse.builder()
                        .sessionId(session.getSessionId())
                        .stage(AgentStage.PENDING_CONFIRMATION)
                        .replyText("抱歉，刚才提交预约时遇到了医院模拟系统暂时繁忙（" + ex.getMessage()
                                + "）。您不用重新填写信息，可以点击重试确认，或联系人工帮助。")
                        .quickOptions(List.of("重新尝试确认", "联系人工帮助", "取消整个办理任务"))
                        .confirmCard(session.getPendingConfirmCard())
                        .build();
            }
            throw ex;
        }
    }

    /**
     * 修改或重新安排任务计划（允许用户随时修改医院、日期或协作偏好）
     */
    public ChatResponse modifyPlan(ModifyPlanRequest request) {
        AgentSessionState session = requireSession(request.getSessionId());
        if (request.getHospitalName() != null && !request.getHospitalName().isBlank()) {
            session.setRawHospital(request.getHospitalName().trim());
            session.setEntityConfirmed(false);
        }
        if (request.getDeptName() != null && !request.getDeptName().isBlank()) {
            session.setRawDept(request.getDeptName().trim());
            session.setEntityConfirmed(false);
        }
        if (request.getExpectedDate() != null) {
            session.setExpectedDate(request.getExpectedDate());
        }
        if (request.getTimePeriod() != null && !request.getTimePeriod().isBlank()) {
            session.setSelectedPeriod(request.getTimePeriod());
            session.setSelectedPeriodLabel("AFTERNOON".equalsIgnoreCase(request.getTimePeriod())
                    ? "下午 14:30-15:00" : "上午 09:00-09:30");
        }
        if (request.getNeedAccompany() != null) {
            session.setNeedAccompany(request.getNeedAccompany());
        }
        if (request.getNeedTravelRemind() != null) {
            session.setNeedTravelRemind(request.getNeedTravelRemind());
        }
        if (request.getNeedNotifyFamily() != null) {
            session.setNeedNotifyFamily(request.getNeedNotifyFamily());
        }
        session.setPendingConfirmCard(null);
        session.setPendingAlternativeSlots(new ArrayList<>());

        if (session.getRawHospital() != null && session.getRawDept() != null && !session.isEntityConfirmed()) {
            HospitalMatchTool.MatchResult match = hospitalMatchTool.matchHospitalAndDept(
                    session.getRawHospital(), session.getRawDept());
            session.setStandardHospital(match.getStandardHospital() != null ? match.getStandardHospital() : session.getRawHospital());
            session.setStandardDept(match.getStandardDept() != null ? match.getStandardDept() : session.getRawDept());
            session.setEntityConfirmed(true);
        }

        ChatResponse missing = askNextMissingSlotIfAny(session);
        if (missing != null) {
            return missing;
        }
        return buildPlanAndAskConfirmation(session, false);
    }

    /**
     * 取消整个复诊办理任务（不直接报错终止，温和告知并提供重新开始入口）
     */
    public ChatResponse cancelTask(CancelTaskRequest request) {
        AgentSessionState session = requireSession(request.getSessionId());
        if (session.getBookingNo() != null) {
            appointmentQueryTool.cancelBooking(session.getBookingNo());
        }
        session.setStage(AgentStage.CANCELLED);
        session.setPendingConfirmCard(null);
        session.setPendingAlternativeSlots(new ArrayList<>());
        return ChatResponse.builder()
                .sessionId(session.getSessionId())
                .stage(AgentStage.CANCELLED)
                .replyText("好的，已经为您取消了本次复诊办理任务，不会产生任何预约或通知。如果您之后还需要安排复诊，随时告诉我一声就行。")
                .quickOptions(List.of("重新安排一次复诊"))
                .build();
    }

    public AgentSessionState getSession(String sessionId) {
        return requireSession(sessionId);
    }

    private ChatResponse handleEntityConfirmationTurn(AgentSessionState session, String userMessage, NluResult nlu) {
        if (nlu.getIntent() == UserIntent.CONFIRM_NO || userMessage.contains("不是") || userMessage.contains("重新说")) {
            session.setRawHospital(null);
            session.setRawDept(null);
            session.setStandardHospital(null);
            session.setStandardDept(null);
            session.setEntityConfirmed(false);
            session.setPendingCandidates(new ArrayList<>());
            session.setStage(AgentStage.COLLECTING_INFO);
            session.setCurrentAskingSlot("hospital");
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.COLLECTING_INFO)
                    .replyText("好的，那请您再说一次您想去哪家医院复诊呢？")
                    .quickOptions(List.of("市第一人民医院", "市中心医院"))
                    .build();
        }

        // 检查用户是否直接点击或确认了某个候选
        for (String candidate : session.getPendingCandidates()) {
            String[] parts = candidate.split(" - ");
            if (parts.length == 2 && (userMessage.contains(candidate)
                    || (userMessage.contains(parts[0]) && userMessage.contains(parts[1]))
                    || nlu.getIntent() == UserIntent.CONFIRM_YES)) {
                session.setStandardHospital(parts[0]);
                session.setStandardDept(parts[1]);
                session.setEntityConfirmed(true);
                session.setPendingCandidates(new ArrayList<>());
                session.setStage(AgentStage.COLLECTING_INFO);
                return null; // 继续推进到下一步
            }
        }
        return null;
    }

    private boolean tryPickAlternativeSlot(AgentSessionState session, String userMessage, NluResult nlu) {
        List<AppointmentQueryTool.SlotOption> alts = session.getPendingAlternativeSlots();
        if (alts.isEmpty()) {
            return false;
        }
        for (AppointmentQueryTool.SlotOption alt : alts) {
            String dateStr = alt.getDate().toString();
            String periodCn = "MORNING".equalsIgnoreCase(alt.getTimePeriod()) ? "上午" : "下午";
            if (userMessage.contains(dateStr)
                    || (nlu.getExpectedDate() != null && nlu.getExpectedDate().equals(alt.getDate()))
                    || (userMessage.contains(periodCn) && alts.size() == 1)) {
                applySlotOption(session, alt);
                return true;
            }
        }
        if (userMessage.contains("第一个") || userMessage.contains("第1个") || nlu.getIntent() == UserIntent.CONFIRM_YES) {
            applySlotOption(session, alts.get(0));
            return true;
        }
        if ((userMessage.contains("第二个") || userMessage.contains("第2个")) && alts.size() > 1) {
            applySlotOption(session, alts.get(1));
            return true;
        }
        return false;
    }

    private void applySlotOption(AgentSessionState session, AppointmentQueryTool.SlotOption alt) {
        session.setExpectedDate(alt.getDate());
        session.setSelectedPeriod(alt.getTimePeriod());
        session.setSelectedPeriodLabel(alt.getPeriodLabel());
        session.setPendingAlternativeSlots(new ArrayList<>());
    }

    private void mergeExtractedSlots(AgentSessionState session, NluResult nlu) {
        if (nlu.getRawHospital() != null) {
            if (!nlu.getRawHospital().equals(session.getRawHospital())) {
                session.setRawHospital(nlu.getRawHospital());
                session.setEntityConfirmed(false);
                session.setPendingConfirmCard(null);
            }
        }
        if (nlu.getRawDept() != null) {
            if (!nlu.getRawDept().equals(session.getRawDept())) {
                session.setRawDept(nlu.getRawDept());
                session.setEntityConfirmed(false);
                session.setPendingConfirmCard(null);
            }
        }
        if (nlu.getExpectedDate() != null) {
            if (!nlu.getExpectedDate().equals(session.getExpectedDate())) {
                session.setExpectedDate(nlu.getExpectedDate());
                session.setPendingConfirmCard(null);
                session.setPendingAlternativeSlots(new ArrayList<>());
            }
        }
        if (nlu.getTimePeriod() != null) {
            session.setSelectedPeriod(nlu.getTimePeriod());
            session.setSelectedPeriodLabel("AFTERNOON".equalsIgnoreCase(nlu.getTimePeriod())
                    ? "下午 14:30-15:00" : "上午 09:00-09:30");
        }
        if (nlu.getAcceptOtherDate() != null) {
            session.setAcceptOtherDate(nlu.getAcceptOtherDate());
        }
        if (nlu.getNeedAccompany() != null) {
            session.setNeedAccompany(nlu.getNeedAccompany());
        }
        if (nlu.getNeedTravelRemind() != null) {
            session.setNeedTravelRemind(nlu.getNeedTravelRemind());
        }
        if (nlu.getNeedNotifyFamily() != null) {
            session.setNeedNotifyFamily(nlu.getNeedNotifyFamily());
        }
    }

    /**
     * 严格按优先级检查缺失项，每次只提 1 个主要问题
     */
    private ChatResponse askNextMissingSlotIfAny(AgentSessionState session) {
        session.setStage(AgentStage.COLLECTING_INFO);

        if (session.getRawHospital() == null && session.getStandardHospital() == null) {
            session.setCurrentAskingSlot("hospital");
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.COLLECTING_INFO)
                    .replyText("好的，我来帮您安排复诊。请问您这次想去哪家医院呢？")
                    .quickOptions(List.of("市第一人民医院", "市中心医院"))
                    .build();
        }
        if (session.getRawDept() == null && session.getStandardDept() == null) {
            session.setCurrentAskingSlot("dept");
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.COLLECTING_INFO)
                    .replyText("请问您这次要去哪个科室复诊呢？（也可以直接说您想复查心脏、血糖还是骨科）")
                    .quickOptions(List.of("心血管内科", "内分泌科", "骨科"))
                    .build();
        }
        if (session.getExpectedDate() == null) {
            session.setCurrentAskingSlot("expectedDate");
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.COLLECTING_INFO)
                    .replyText("请问您希望哪一天去复诊呢？您可以说“明天”“后天”或者具体日期。")
                    .quickOptions(List.of("明天", "后天", "下周三"))
                    .build();
        }
        if (session.getAcceptOtherDate() == null) {
            session.setCurrentAskingSlot("acceptOtherDate");
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.COLLECTING_INFO)
                    .replyText("如果 " + session.getExpectedDate() + " 当天号源已满，您是否接受改约附近其他有号的日期？")
                    .quickOptions(List.of("接受其他日期", "只看这一天"))
                    .build();
        }
        if (session.getNeedAccompany() == null) {
            session.setCurrentAskingSlot("needAccompany");
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.COLLECTING_INFO)
                    .replyText("这次去医院复诊，您需要家属陪同吗？")
                    .quickOptions(List.of("需要家属陪同", "不用陪同，我自己去"))
                    .build();
        }
        if (session.getNeedTravelRemind() == null) {
            session.setCurrentAskingSlot("needTravelRemind");
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.COLLECTING_INFO)
                    .replyText("需要我在出发前提前给您发送出行提醒吗？")
                    .quickOptions(List.of("需要出发提醒", "不用提醒"))
                    .build();
        }
        if (session.getNeedNotifyFamily() == null) {
            session.setCurrentAskingSlot("needNotifyFamily");
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.COLLECTING_INFO)
                    .replyText("最后确认一下，需要帮您把复诊时间通知给家属吗？")
                    .quickOptions(List.of("需要通知家属", "暂不通知家属"))
                    .build();
        }

        session.setCurrentAskingSlot(null);
        return null;
    }

    /**
     * 编排模拟工具，检查号源与日程冲突，构建完整任务计划并进入二次明确确认闸门
     */
    private ChatResponse buildPlanAndAskConfirmation(AgentSessionState session, boolean simulateToolFailure) {
        // 1. 预约号源查询（含工具调用失败与无号源异常处理）
        AppointmentQueryTool.SlotQueryResult slotResult;
        try {
            slotResult = appointmentQueryTool.querySlots(
                    session.getStandardHospital(),
                    session.getStandardDept(),
                    session.getExpectedDate(),
                    simulateToolFailure
            );
        } catch (BusinessException ex) {
            session.setStage(AgentStage.PLAN_GENERATED);
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.PLAN_GENERATED)
                    .replyText("抱歉，刚才查询医院号源时遇到了系统繁忙（" + ex.getMessage()
                            + "）。您的需求我都记着呢，您可以点下方重试，或者先换一个日期。")
                    .quickOptions(List.of("重新查询号源", "联系人工帮助", "取消整个办理任务"))
                    .build();
        }

        if (!slotResult.isAvailable()) {
            session.setStage(AgentStage.PLAN_GENERATED);
            session.setPendingAlternativeSlots(slotResult.getAlternativeSlots());
            StringBuilder altDesc = new StringBuilder();
            List<String> options = new ArrayList<>();
            for (AppointmentQueryTool.SlotOption alt : slotResult.getAlternativeSlots()) {
                String label = alt.getDate() + " " + alt.getPeriodLabel();
                if (!altDesc.isEmpty()) {
                    altDesc.append("、");
                }
                altDesc.append(label);
                if (options.size() < 2) {
                    options.add("选 " + label);
                }
            }
            options.add("取消整个办理任务");
            String reply = session.getExpectedDate() + " 当天【" + session.getStandardHospital() + " "
                    + session.getStandardDept() + "】暂无可预约时段。"
                    + (Boolean.TRUE.equals(session.getAcceptOtherDate())
                    ? "附近还有这些时段有名额：" + altDesc + "，您看选哪一个合适？"
                    : "您之前说只看这一天，不过附近 " + altDesc + " 还有名额，要改选其中一个还是取消呢？");
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.PLAN_GENERATED)
                    .replyText(reply)
                    .quickOptions(options)
                    .build();
        }

        // 匹配当前时段（默认选匹配到的第一个时段或用户指定的时段）
        AppointmentQueryTool.SlotOption chosenSlot = slotResult.getMatchedSlots().stream()
                .filter(s -> s.getTimePeriod().equalsIgnoreCase(session.getSelectedPeriod()))
                .findFirst()
                .orElse(slotResult.getMatchedSlots().get(0));
        session.setSelectedPeriod(chosenSlot.getTimePeriod());
        session.setSelectedPeriodLabel(chosenSlot.getPeriodLabel());

        // 2. 日程冲突检查（若冲突不终止对话，明确说明原因并给出备选时段）
        ScheduleManageTool.ConflictCheckResult conflict = scheduleManageTool.checkConflict(
                session.getElderId(), session.getExpectedDate(), session.getSelectedPeriod());
        if (conflict.isHasConflict()) {
            session.setStage(AgentStage.PLAN_GENERATED);
            List<AppointmentQueryTool.SlotOption> altChoices = new ArrayList<>();
            slotResult.getMatchedSlots().stream()
                    .filter(s -> !s.getTimePeriod().equalsIgnoreCase(session.getSelectedPeriod()))
                    .findFirst()
                    .ifPresent(altChoices::add);
            if (!slotResult.getAlternativeSlots().isEmpty()) {
                altChoices.add(slotResult.getAlternativeSlots().get(0));
            }
            session.setPendingAlternativeSlots(altChoices);

            List<String> options = new ArrayList<>();
            StringBuilder altText = new StringBuilder();
            for (AppointmentQueryTool.SlotOption opt : altChoices) {
                String label = opt.getDate() + " " + opt.getPeriodLabel();
                if (!altText.isEmpty()) {
                    altText.append(" 或 ");
                }
                altText.append(label);
                if (options.size() < 2) {
                    options.add("改到 " + label);
                }
            }
            options.add("取消整个办理任务");
            return ChatResponse.builder()
                    .sessionId(session.getSessionId())
                    .stage(AgentStage.PLAN_GENERATED)
                    .replyText("注意啦！" + session.getExpectedDate() + " 上午您已经有【" + conflict.getConflictTitle()
                            + "】的安排，时间冲突了。建议您改到 " + altText + "，请问您想选哪一个？")
                    .quickOptions(options)
                    .build();
        }

        // 3. 准备材料清单、出行建议与家属对象信息
        List<String> materials = hospitalMatchTool.getRequiredMaterials(session.getStandardHospital(), session.getStandardDept());
        TravelPlanTool.TravelAdvice travel = travelPlanTool.planTravel(
                session.getElderId(), session.getStandardHospital(), session.getExpectedDate(), session.getSelectedPeriod(), null);
        String familyTarget = Boolean.TRUE.equals(session.getNeedNotifyFamily())
                ? familyNotifyTool.getAuthorizedFamilyDisplay(session.getElderId())
                : "不通知家属";

        session.setRequiredMaterials(materials);
        session.setSuggestedDepartTime(travel.getSuggestedDepartTime());
        session.setTravelFriendlyTips(travel.getFriendlyTips());
        session.setAuthorizedFamilyDisplay(familyTarget);

        // 4. 生成 7 步清晰任务计划（对应《需求拆解》4.2 节）
        List<ChatResponse.TaskPlanStep> steps = List.of(
                new ChatResponse.TaskPlanStep(1, "查询可预约日期", session.getExpectedDate() + " 有余号（剩余 " + chosenSlot.getRemainingCount() + " 个）", "已完成"),
                new ChatResponse.TaskPlanStep(2, "选择复诊时间", session.getExpectedDate() + " " + session.getSelectedPeriodLabel(), "待确认"),
                new ChatResponse.TaskPlanStep(3, "生成复诊材料清单", String.join("、", materials), "已生成"),
                new ChatResponse.TaskPlanStep(4, "检查用户日程是否冲突", "该时段无已有日程冲突", "已通过"),
                new ChatResponse.TaskPlanStep(5, "生成出发时间建议", travel.getFriendlyTips(), "已生成"),
                new ChatResponse.TaskPlanStep(6, "创建复诊提醒", Boolean.TRUE.equals(session.getNeedTravelRemind()) ? "同时创建复诊与出发提醒" : "仅创建复诊提醒", "待确认"),
                new ChatResponse.TaskPlanStep(7, "通知指定家属", familyTarget + (Boolean.TRUE.equals(session.getNeedAccompany()) ? "（备注：需陪同）" : ""), "待确认")
        );
        session.setTaskPlan(steps);

        // 5. 构建含 5 项必显要素的关键操作二次确认卡片（对应《需求拆解》4.4 节）
        String impact = "确认后将占用该模拟号源、在您的日程表中写入复诊提醒"
                + (Boolean.TRUE.equals(session.getNeedNotifyFamily()) ? "，并向【" + familyTarget + "】发送复诊通知消息。" : "（不会向家属发送消息）。");

        ChatResponse.ConfirmCard confirmCard = ChatResponse.ConfirmCard.builder()
                .actionType(SensitiveActionType.SUBMIT_APPOINTMENT)
                .actionLabel(SensitiveActionType.SUBMIT_APPOINTMENT.getLabel())
                .hospitalAndDept(session.getStandardHospital() + " - " + session.getStandardDept())
                .dateAndTime(session.getExpectedDate() + " " + session.getSelectedPeriodLabel())
                .notifyTarget(familyTarget)
                .possibleImpact(impact)
                .build();

        session.setPendingConfirmCard(confirmCard);
        session.setStage(AgentStage.PENDING_CONFIRMATION);

        return ChatResponse.builder()
                .sessionId(session.getSessionId())
                .stage(AgentStage.PENDING_CONFIRMATION)
                .replyText("我已经为您查好号源、确认没有日程冲突，并整理好了出行和材料计划。"
                        + "在正式提交前，请您仔细核对下方的确认卡片，点击【确认办理】我才会执行预约和通知。")
                .quickOptions(List.of("暂不办理，我想修改"))
                .taskPlan(steps)
                .confirmCard(confirmCard)
                .build();
    }

    private AgentSessionState getOrCreateSession(String sessionId, Long elderId) {
        if (sessionId != null && !sessionId.isBlank() && sessionStore.containsKey(sessionId)) {
            return sessionStore.get(sessionId);
        }
        String id = (sessionId != null && !sessionId.isBlank())
                ? sessionId : "sess-" + UUID.randomUUID().toString().substring(0, 8);
        AgentSessionState state = new AgentSessionState();
        state.setSessionId(id);
        state.setElderId(elderId != null ? elderId : 1L);
        sessionStore.put(id, state);
        return state;
    }

    private AgentSessionState requireSession(String sessionId) {
        AgentSessionState state = sessionStore.get(sessionId);
        if (state == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "未找到对应的复诊会话，请重新发起对话");
        }
        return state;
    }
}
