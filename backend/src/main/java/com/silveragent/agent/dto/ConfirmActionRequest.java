package com.silveragent.agent.dto;

import com.silveragent.agent.enums.SensitiveActionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 关键操作明确确认请求
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmActionRequest {

    @NotBlank(message = "会话ID不能为空")
    private String sessionId;

    @NotNull(message = "必须指定待确认的操作类型")
    private SensitiveActionType actionType;

    /** true 表示明确确认执行；false 表示暂不执行返回修改 */
    private boolean confirmed;

    /** 仅测试用：触发提交预约时的模拟工具故障 */
    @Builder.Default
    private boolean simulateToolFailure = false;
}
