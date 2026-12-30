package com.silveragent.schedule.tool;

import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * 日程管理模拟工具默认本地实现（与 sql/init.sql 一致：今天+2天上午预置“社区老人健康体检”冲突）
 * TODO(李彝杰): 迭代阶段接入 MyBatis-Plus 读写 user_schedule 表
 */
@Service
public class DefaultScheduleManageTool implements ScheduleManageTool {

    @Override
    public ConflictCheckResult checkConflict(Long elderId, LocalDate date, String timePeriod) {
        LocalDate conflictDay = LocalDate.now().plusDays(2);
        if (date != null && date.equals(conflictDay) && "MORNING".equalsIgnoreCase(timePeriod)) {
            return ConflictCheckResult.builder()
                    .hasConflict(true)
                    .conflictTitle("社区老人健康体检")
                    .suggestedAlternativePeriod("AFTERNOON")
                    .build();
        }
        return ConflictCheckResult.builder().hasConflict(false).build();
    }

    @Override
    public String createReminders(Long elderId, String hospitalName, String deptName, LocalDate date, String timePeriod, String departTime, boolean needTravelRemind) {
        String periodCn = "MORNING".equalsIgnoreCase(timePeriod) ? "上午" : "下午";
        if (needTravelRemind) {
            return "已创建复诊提醒（" + date + " " + periodCn + " " + hospitalName + deptName + "）及出发提醒（" + departTime + "）";
        }
        return "已创建复诊提醒（" + date + " " + periodCn + " " + hospitalName + deptName + "）";
    }
}
