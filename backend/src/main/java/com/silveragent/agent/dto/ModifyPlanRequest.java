package com.silveragent.agent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 修改或重新安排任务计划请求
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ModifyPlanRequest {

    @NotBlank(message = "会话ID不能为空")
    private String sessionId;

    private String hospitalName;
    private String deptName;
    private LocalDate expectedDate;
    private String timePeriod;
    private Boolean needAccompany;
    private Boolean needTravelRemind;
    private Boolean needNotifyFamily;
}
