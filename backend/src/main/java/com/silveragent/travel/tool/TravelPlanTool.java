package com.silveragent.travel.tool;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 模拟工具4：适老化出行规划工具
 * 负责人：雷洪（后续结合 sys_user 住址与 hospital_dept 车程计算）
 */
public interface TravelPlanTool {

    TravelAdvice planTravel(Long elderId, String hospitalName, LocalDate date, String timePeriod, String transport);

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class TravelAdvice {
        private String originAddress;
        private String transport;
        private int estimatedMinutes;
        private String suggestedDepartTime;
        private String friendlyTips;
    }
}
