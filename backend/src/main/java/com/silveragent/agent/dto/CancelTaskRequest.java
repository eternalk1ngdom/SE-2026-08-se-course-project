package com.silveragent.agent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 取消当前整个复诊办理任务请求
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CancelTaskRequest {

    @NotBlank(message = "会话ID不能为空")
    private String sessionId;

    private String reason;
}
