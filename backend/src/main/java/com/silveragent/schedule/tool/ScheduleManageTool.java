package com.silveragent.schedule.tool;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 模拟工具3：用户日程冲突检查与复诊/出发提醒创建工具
 * 负责人：李彝杰（后续接入 user_schedule 表）
 */
public interface ScheduleManageTool {

    ConflictCheckResult checkConflict(Long elderId, LocalDate date, String timePeriod);

    String createReminders(Long elderId, String hospitalName, String deptName, LocalDate date, String timePeriod, String departTime, boolean needTravelRemind);

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class ConflictCheckResult {
        private boolean hasConflict;
        private String conflictTitle;
        private String suggestedAlternativePeriod;
    }
}
