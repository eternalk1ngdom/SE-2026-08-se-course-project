package com.silveragent.family.tool;

import java.time.LocalDate;

/**
 * 模拟工具5：家属通知工具（必须在获得老人明确确认后才能调用）
 * 负责人：雷洪（后续接入 family_auth 与 family_notification 表）
 */
public interface FamilyNotifyTool {

    String getAuthorizedFamilyDisplay(Long elderId);

    String sendNotification(Long elderId, String hospitalName, String deptName, LocalDate date, String timePeriod, boolean needAccompany, boolean confirmedByElder);
}
