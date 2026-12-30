package com.silveragent.agent.enums;

import lombok.Getter;

/**
 * 必须经用户明确二次确认的 5 类敏感操作（对应《需求拆解》4.4 节）
 */
@Getter
public enum SensitiveActionType {

    SUBMIT_APPOINTMENT("提交医院复诊预约、创建提醒并按需通知家属"),
    MODIFY_OR_CANCEL_APPOINTMENT("修改或取消已提交的医院复诊预约"),
    CREATE_REMINDER("创建复诊与出发日程提醒"),
    NOTIFY_FAMILY("向已授权家属账号发送复诊时间和陪同需求"),
    MODIFY_CONFIRMED_PLAN("修改已确认的复诊协同计划");

    private final String label;

    SensitiveActionType(String label) {
        this.label = label;
    }
}
