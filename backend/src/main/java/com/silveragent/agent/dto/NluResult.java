package com.silveragent.agent.dto;

import com.silveragent.agent.enums.UserIntent;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 大模型或本地规则引擎输出的结构化语义解析结果
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NluResult {

    private UserIntent intent;
    private String rawHospital;
    private String rawDept;
    private LocalDate expectedDate;
    private String timePeriod; // MORNING / AFTERNOON
    private Boolean acceptOtherDate;
    private Boolean needAccompany;
    private Boolean needTravelRemind;
    private Boolean needNotifyFamily;
    private boolean userChangedHospitalOrDate;
}
