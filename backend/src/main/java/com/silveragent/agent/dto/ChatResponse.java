package com.silveragent.agent.dto;

import com.silveragent.agent.enums.AgentStage;
import com.silveragent.agent.enums.SensitiveActionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 智能体对话响应（面向适老化前端渲染）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatResponse {

    private String sessionId;
    private AgentStage stage;
    private String replyText;

    /** 快捷选择按钮（适老化限制：最多返回 3 个，避免信息过载） */
    private List<String> quickOptions;

    /** 是否触发紧急急救预警 */
    private boolean emergencyAlert;

    /** 是否触发医疗诊断/用药边界拒绝 */
    private boolean medicalBoundaryRefused;

    /** 任务拆解计划（含查号、选时间、材料、冲突检查、出行建议、提醒、通知家属） */
    private List<TaskPlanStep> taskPlan;

    /** 关键操作明确二次确认卡片（含 5 项必显要素） */
    private ConfirmCard confirmCard;

    /** 办结后生成的适老化复诊事项卡片（含 5 项必显要素） */
    private SummaryCard summaryCard;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TaskPlanStep {
        private int stepNo;
        private String title;
        private String detail;
        private String status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConfirmCard {
        private SensitiveActionType actionType;
        /** 即将执行的操作 */
        private String actionLabel;
        /** 医院和科室 */
        private String hospitalAndDept;
        /** 日期及时间 */
        private String dateAndTime;
        /** 将通知的对象 */
        private String notifyTarget;
        /** 可能产生的影响 */
        private String possibleImpact;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SummaryCard {
        private String bookingNo;
        /** 预约时间 */
        private String visitDateTime;
        /** 医院科室 */
        private String hospitalAndDept;
        /** 所需材料 */
        private List<String> requiredMaterials;
        /** 建议出发时间 */
        private String suggestedDepartTime;
        /** 家属通知状态 */
        private String familyNotifyStatus;
        /** 日程提醒状态 */
        private String reminderStatus;
    }
}
