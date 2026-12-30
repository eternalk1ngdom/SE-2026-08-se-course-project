package com.silveragent.travel.tool;

import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * 出行规划模拟工具默认本地实现
 * TODO(雷洪): 迭代阶段读取 sys_user 住址和常用交通方式、hospital_dept 车程分钟数
 */
@Service
public class DefaultTravelPlanTool implements TravelPlanTool {

    @Override
    public TravelAdvice planTravel(Long elderId, String hospitalName, LocalDate date, String timePeriod, String transport) {
        String actualTransport = (transport == null || transport.isBlank()) ? "打车" : transport;
        int minutes = "市中心医院".equals(hospitalName) ? 35 : 25;
        String departClock = "MORNING".equalsIgnoreCase(timePeriod) ? "08:05" : "13:35";
        String departFull = (date != null ? date.toString() + " " : "") + departClock;
        return TravelAdvice.builder()
                .originAddress("阳光花园小区3栋2单元")
                .transport(actualTransport)
                .estimatedMinutes(minutes)
                .suggestedDepartTime(departFull)
                .friendlyTips("从阳光花园小区" + actualTransport + "前往" + hospitalName + "约需" + minutes + "分钟，建议提前预留候诊时间，于 " + departFull + " 出发。")
                .build();
    }
}
