package com.silveragent.agent.enums;

/**
 * 复诊对话确定性状态机阶段
 */
public enum AgentStage {
    /** 初始空闲 */
    IDLE,
    /** 医院或科室口语模糊匹配待用户确认 */
    CONFIRMING_ENTITY,
    /** 信息采集中（严格一次只问一个主要问题） */
    COLLECTING_INFO,
    /** 已生成任务计划（或遇到号源/冲突异常等待用户选择备选方案） */
    PLAN_GENERATED,
    /** 等待用户对关键操作进行明确二次确认 */
    PENDING_CONFIRMATION,
    /** 复诊协同办理已完成（输出适老化事项卡片） */
    COMPLETED,
    /** 用户已主动取消整个办理任务 */
    CANCELLED,
    /** 检测到紧急健康症状，立即中止普通预约并提示急救 */
    EMERGENCY_STOPPED
}
