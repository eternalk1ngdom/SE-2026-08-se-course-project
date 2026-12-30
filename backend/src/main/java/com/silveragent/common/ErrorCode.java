package com.silveragent.common;

import lombok.Getter;

/**
 * 全局统一业务错误码
 */
@Getter
public enum ErrorCode {

    SUCCESS(200, "操作成功"),
    BAD_REQUEST(400, "输入信息格式有误，请重新核对"),
    UNAUTHORIZED(401, "请先登录后再进行操作"),
    FORBIDDEN(403, "您尚未获得老人授权，无法查看或操作该复诊信息"),
    NOT_FOUND(404, "未找到对应的记录"),
    CONFLICT(409, "当前时段存在号源已满或日程冲突"),
    INTERNAL_ERROR(500, "系统开小差了，请稍后再试或点击人工帮助"),
    TOOL_UNAVAILABLE(503, "模拟办理服务暂时不可用，您可以稍后重试或联系人工帮助");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
