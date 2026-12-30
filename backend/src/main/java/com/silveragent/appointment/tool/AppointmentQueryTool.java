package com.silveragent.appointment.tool;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

/**
 * 模拟工具2：医院复诊号源查询与预约工具
 * 负责人：李彝杰（后续接入 appointment_slot 与 followup_task 表）
 */
public interface AppointmentQueryTool {

    SlotQueryResult querySlots(String hospitalName, String deptName, LocalDate expectedDate, boolean forceFailure);

    String confirmBooking(Long elderId, String hospitalName, String deptName, LocalDate date, String timePeriod, boolean forceFailure);

    void cancelBooking(String bookingNo);

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class SlotOption {
        private LocalDate date;
        private String timePeriod; // MORNING / AFTERNOON
        private String periodLabel; // 上午 09:00-09:30 / 下午 14:30-15:00
        private int remainingCount;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class SlotQueryResult {
        private boolean available;
        private List<SlotOption> matchedSlots;
        private List<SlotOption> alternativeSlots;
    }
}
