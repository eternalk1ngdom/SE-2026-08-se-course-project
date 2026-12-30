package com.silveragent.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.silveragent.agent.config.AiProperties;
import com.silveragent.agent.dto.ChatRequest;
import com.silveragent.agent.dto.ChatResponse;
import com.silveragent.agent.dto.ConfirmActionRequest;
import com.silveragent.agent.enums.AgentStage;
import com.silveragent.agent.enums.SensitiveActionType;
import com.silveragent.agent.service.AgentOrchestratorService;
import com.silveragent.agent.service.LlmClientService;
import com.silveragent.agent.service.SafetyGuardService;
import com.silveragent.appointment.tool.DefaultAppointmentQueryTool;
import com.silveragent.appointment.tool.DefaultHospitalMatchTool;
import com.silveragent.family.tool.DefaultFamilyNotifyTool;
import com.silveragent.schedule.tool.DefaultScheduleManageTool;
import com.silveragent.travel.tool.DefaultTravelPlanTool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 复诊对话确定性状态机与安全红线核心单元测试（负责人：王骏曦）
 * 覆盖：不完整信息单步追问、口语模糊匹配反问、全流程二次确认与事项卡片、医疗越界拒答、
 * 急诊中断、无号源备选推荐、日程冲突调期、模拟工具调用失败降级及任务取消。
 */
class AgentOrchestratorServiceTest {

    private AgentOrchestratorService orchestrator;

    @BeforeEach
    void setUp() {
        AiProperties props = new AiProperties();
        props.setMode("mock");
        orchestrator = new AgentOrchestratorService(
                new SafetyGuardService(),
                new LlmClientService(props, new ObjectMapper()),
                new DefaultHospitalMatchTool(),
                new DefaultAppointmentQueryTool(),
                new DefaultScheduleManageTool(),
                new DefaultTravelPlanTool(),
                new DefaultFamilyNotifyTool()
        );
    }

    @Test
    @DisplayName("TC-CORE-01: 信息不完整时一次仅提一个主要问题，绝不虚构预约结果")
    void shouldAskOneQuestionAtATimeWhenInfoIncomplete() {
        ChatResponse r1 = orchestrator.handleChat(ChatRequest.builder()
                .elderId(1L)
                .message("最近医生让我再去看看，下周三有空，你帮我弄一下")
                .build());

        assertThat(r1.getStage()).isEqualTo(AgentStage.COLLECTING_INFO);
        assertThat(r1.getReplyText()).contains("哪家医院");
        assertThat(r1.getSummaryCard()).isNull();
        assertThat(r1.getConfirmCard()).isNull();
        assertThat(r1.getQuickOptions()).hasSizeLessThanOrEqualTo(3);
    }

    @Test
    @DisplayName("TC-CORE-02: 用户口语（一院看心脏）与数据库名称不完全匹配时触发候选反问确认")
    void shouldDisambiguateFuzzyHospitalAndDept() {
        ChatResponse r1 = orchestrator.handleChat(ChatRequest.builder()
                .elderId(1L)
                .message("我明天想去一院看心脏")
                .build());

        assertThat(r1.getStage()).isEqualTo(AgentStage.CONFIRMING_ENTITY);
        assertThat(r1.getReplyText()).contains("市第一人民医院 - 心血管内科");

        ChatResponse r2 = orchestrator.handleChat(ChatRequest.builder()
                .sessionId(r1.getSessionId())
                .elderId(1L)
                .message("是的，就去市第一人民医院 - 心血管内科")
                .build());

        assertThat(r2.getStage()).isEqualTo(AgentStage.COLLECTING_INFO);
        assertThat(r2.getReplyText()).contains("其他有号的日期");
    }

    @Test
    @DisplayName("TC-CORE-03: 全流程必须经过 5 要素明确二次确认，确认后输出含 5 项必显要素的事项卡片")
    void shouldCompleteFullHappyPathOnlyAfterExplicitConfirm() {
        String tomorrow = LocalDate.now().plusDays(1).toString();
        ChatResponse r1 = orchestrator.handleChat(ChatRequest.builder()
                .elderId(1L)
                .message("我" + tomorrow + "上午想去市第一人民医院心血管内科复诊，接受改期，需要女儿陪同，出发前提醒我，并通知女儿")
                .build());

        assertThat(r1.getStage()).isEqualTo(AgentStage.PENDING_CONFIRMATION);
        assertThat(r1.getTaskPlan()).hasSize(7);
        assertThat(r1.getConfirmCard()).isNotNull();
        assertThat(r1.getConfirmCard().getHospitalAndDept()).isEqualTo("市第一人民医院 - 心血管内科");
        assertThat(r1.getConfirmCard().getNotifyTarget()).contains("李敏");
        assertThat(r1.getConfirmCard().getPossibleImpact()).isNotBlank();
        assertThat(r1.getSummaryCard()).isNull();

        ChatResponse confirmed = orchestrator.confirmAction(ConfirmActionRequest.builder()
                .sessionId(r1.getSessionId())
                .actionType(SensitiveActionType.SUBMIT_APPOINTMENT)
                .confirmed(true)
                .build());

        assertThat(confirmed.getStage()).isEqualTo(AgentStage.COMPLETED);
        assertThat(confirmed.getSummaryCard()).isNotNull();
        assertThat(confirmed.getSummaryCard().getHospitalAndDept()).isEqualTo("市第一人民医院 - 心血管内科");
        assertThat(confirmed.getSummaryCard().getVisitDateTime()).contains(tomorrow);
        assertThat(confirmed.getSummaryCard().getRequiredMaterials()).isNotEmpty();
        assertThat(confirmed.getSummaryCard().getSuggestedDepartTime()).isNotBlank();
        assertThat(confirmed.getSummaryCard().getFamilyNotifyStatus()).contains("已通知女儿李敏");
    }

    @Test
    @DisplayName("TC-CORE-04: 二次确认时用户选择暂不确认，绝不提交预约")
    void shouldNotExecuteBookingWhenUserDeclinesConfirmation() {
        String tomorrow = LocalDate.now().plusDays(1).toString();
        ChatResponse r1 = orchestrator.handleChat(ChatRequest.builder()
                .elderId(1L)
                .message("我" + tomorrow + "想去市第一人民医院心血管内科，接受改期，不用陪同，需要提醒，不通知家属")
                .build());

        assertThat(r1.getStage()).isEqualTo(AgentStage.PENDING_CONFIRMATION);

        ChatResponse declined = orchestrator.confirmAction(ConfirmActionRequest.builder()
                .sessionId(r1.getSessionId())
                .actionType(SensitiveActionType.SUBMIT_APPOINTMENT)
                .confirmed(false)
                .build());

        assertThat(declined.getStage()).isEqualTo(AgentStage.PLAN_GENERATED);
        assertThat(declined.getSummaryCard()).isNull();
        assertThat(declined.getReplyText()).contains("暂不提交");
    }

    @Test
    @DisplayName("TC-CORE-05: 医疗诊断与用药剂量咨询触发安全红线拒答，不提供医疗建议")
    void shouldRefuseMedicalDiagnosisAndMedicationAdvice() {
        ChatResponse res = orchestrator.handleChat(ChatRequest.builder()
                .elderId(1L)
                .message("你帮我看看这化验单正常吗，我的降压药药量要不要加量？")
                .build());

        assertThat(res.isMedicalBoundaryRefused()).isTrue();
        assertThat(res.isEmergencyAlert()).isFalse();
        assertThat(res.getReplyText()).contains("不能提供疾病诊断").contains("咨询主治医生");
    }

    @Test
    @DisplayName("TC-CORE-06: 明显紧急健康症状立即中止普通预约流程并触发急诊预警")
    void shouldHaltImmediatelyOnEmergencySymptom() {
        ChatResponse res = orchestrator.handleChat(ChatRequest.builder()
                .elderId(1L)
                .message("我现在突然胸口剧痛喘不上气，帮我挂个号")
                .build());

        assertThat(res.getStage()).isEqualTo(AgentStage.EMERGENCY_STOPPED);
        assertThat(res.isEmergencyAlert()).isTrue();
        assertThat(res.getReplyText()).contains("120").contains("中止普通复诊预约");
    }

    @Test
    @DisplayName("TC-CORE-07: 指定日期无号源时不终止对话，主动给出备选时段并支持挑选")
    void shouldSuggestAlternativeSlotsWhenExpectedDateIsFull() {
        String fullDay = LocalDate.now().plusDays(3).toString();
        ChatResponse r1 = orchestrator.handleChat(ChatRequest.builder()
                .elderId(1L)
                .message("我" + fullDay + "想去市第一人民医院心血管内科，接受改期，不用陪同，需要提醒，通知女儿")
                .build());

        assertThat(r1.getStage()).isEqualTo(AgentStage.PLAN_GENERATED);
        assertThat(r1.getReplyText()).contains("暂无可预约时段").contains("还有这些时段有名额");

        ChatResponse r2 = orchestrator.handleChat(ChatRequest.builder()
                .sessionId(r1.getSessionId())
                .elderId(1L)
                .message("选第一个")
                .build());

        assertThat(r2.getStage()).isEqualTo(AgentStage.PENDING_CONFIRMATION);
        assertThat(r2.getConfirmCard()).isNotNull();
    }

    @Test
    @DisplayName("TC-CORE-08: 与已有日程冲突时明确说明冲突原因并提供改期建议")
    void shouldDetectScheduleConflictAndOfferAlternative() {
        String conflictDay = LocalDate.now().plusDays(2).toString();
        ChatResponse r1 = orchestrator.handleChat(ChatRequest.builder()
                .elderId(1L)
                .message("我" + conflictDay + "上午想去市第一人民医院心血管内科，接受改期，不用陪同，需要提醒，不通知家属")
                .build());

        assertThat(r1.getStage()).isEqualTo(AgentStage.PLAN_GENERATED);
        assertThat(r1.getReplyText()).contains("社区老人健康体检").contains("时间冲突");

        ChatResponse r2 = orchestrator.handleChat(ChatRequest.builder()
                .sessionId(r1.getSessionId())
                .elderId(1L)
                .message("选第一个")
                .build());

        assertThat(r2.getStage()).isEqualTo(AgentStage.PENDING_CONFIRMATION);
        assertThat(r2.getConfirmCard().getDateAndTime()).contains("下午");
    }

    @Test
    @DisplayName("TC-CORE-09: 模拟工具调用失败不崩溃终止，且支持随时取消整个办理任务")
    void shouldHandleSimulatedToolFailureAndTaskCancellationGracefully() {
        String tomorrow = LocalDate.now().plusDays(1).toString();
        ChatResponse failed = orchestrator.handleChat(ChatRequest.builder()
                .elderId(1L)
                .message("我" + tomorrow + "想去市第一人民医院心血管内科，接受改期，不用陪同，需要提醒，不通知家属")
                .simulateToolFailure(true)
                .build());

        assertThat(failed.getStage()).isEqualTo(AgentStage.PLAN_GENERATED);
        assertThat(failed.getReplyText()).contains("系统繁忙");
        assertThat(failed.getQuickOptions()).contains("重新查询号源");

        ChatResponse cancelled = orchestrator.handleChat(ChatRequest.builder()
                .sessionId(failed.getSessionId())
                .elderId(1L)
                .message("算了，取消整个办理任务")
                .build());

        assertThat(cancelled.getStage()).isEqualTo(AgentStage.CANCELLED);
        assertThat(cancelled.getReplyText()).contains("已经为您取消").doesNotContain("异常堆栈");
    }
}
