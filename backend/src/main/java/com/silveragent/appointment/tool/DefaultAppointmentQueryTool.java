package com.silveragent.appointment.tool;

import com.silveragent.common.BusinessException;
import com.silveragent.common.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * 预约查询模拟工具默认本地实现（与 sql/init.sql 场景一致：今天+3天特意设为无号源以测试备选推荐）
 * TODO(李彝杰): 迭代阶段接入 MyBatis-Plus 查询与扣减 appointment_slot 表
 */
@Service
public class DefaultAppointmentQueryTool implements AppointmentQueryTool {

    private volatile boolean globalFaultEnabled = false;

    public void setGlobalFaultEnabled(boolean enabled) {
        this.globalFaultEnabled = enabled;
    }

    public boolean isGlobalFaultEnabled() {
        return this.globalFaultEnabled;
    }

    @Override
    public SlotQueryResult querySlots(String hospitalName, String deptName, LocalDate expectedDate, boolean forceFailure) {
        if (forceFailure || globalFaultEnabled) {
            throw new BusinessException(ErrorCode.TOOL_UNAVAILABLE, "模拟预约查询接口暂时响应超时");
        }
        LocalDate fullDay = LocalDate.now().plusDays(3);
        if (expectedDate != null && expectedDate.equals(fullDay)) {
            return SlotQueryResult.builder()
                    .available(false)
                    .matchedSlots(List.of())
                    .alternativeSlots(List.of(
                            new SlotOption(LocalDate.now().plusDays(2), "AFTERNOON", "下午 14:30-15:00", 3),
                            new SlotOption(LocalDate.now().plusDays(4), "MORNING", "上午 09:30-10:00", 8)
                    ))
                    .build();
        }
        LocalDate target = expectedDate != null ? expectedDate : LocalDate.now().plusDays(1);
        return SlotQueryResult.builder()
                .available(true)
                .matchedSlots(List.of(
                        new SlotOption(target, "MORNING", "上午 09:00-09:30", 5),
                        new SlotOption(target, "AFTERNOON", "下午 14:30-15:00", 3)
                ))
                .alternativeSlots(List.of(
                        new SlotOption(target.plusDays(1), "MORNING", "上午 09:30-10:00", 6)
                ))
                .build();
    }

    @Override
    public String confirmBooking(Long elderId, String hospitalName, String deptName, LocalDate date, String timePeriod, boolean forceFailure) {
        if (forceFailure || globalFaultEnabled) {
            throw new BusinessException(ErrorCode.TOOL_UNAVAILABLE, "模拟医院挂号提交接口暂时故障");
        }
        return "FZ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    @Override
    public void cancelBooking(String bookingNo) {
        // TODO(李彝杰): 归还号源并更新 followup_task 状态为 CANCELLED
    }
}
