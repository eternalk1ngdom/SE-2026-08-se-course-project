package com.silveragent.agent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 老人自然语言/语音转写对话请求
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatRequest {

    /** 会话ID（首轮对话可为空，后端自动生成） */
    private String sessionId;

    /** 老年用户ID（演示默认 1 - 王建国） */
    @Builder.Default
    private Long elderId = 1L;

    /** 用户输入的自然语言或语音转写文本 */
    @NotBlank(message = "请先说出或输入您想办理的内容")
    private String message;

    /** 仅测试用：置为 true 可触发模拟工具调用失败异常，便于验证降级恢复 */
    @Builder.Default
    private boolean simulateToolFailure = false;
}
