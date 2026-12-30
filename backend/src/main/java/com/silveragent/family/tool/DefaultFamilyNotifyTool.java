package com.silveragent.family.tool;

import com.silveragent.common.BusinessException;
import com.silveragent.common.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * 家属通知模拟工具默认本地实现
 * TODO(雷洪): 迭代阶段查询 family_auth 校验授权并写入 family_notification 表
 */
@Service
public class DefaultFamilyNotifyTool implements FamilyNotifyTool {

    @Override
    public String getAuthorizedFamilyDisplay(Long elderId) {
        return "女儿 李敏（已授权家属）";
    }

    @Override
    public String sendNotification(Long elderId, String hospitalName, String deptName, LocalDate date, String timePeriod, boolean needAccompany, boolean confirmedByElder) {
        if (!confirmedByElder) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "未获得老人明确确认，禁止向家属发送通知");
        }
        String periodCn = "MORNING".equalsIgnoreCase(timePeriod) ? "上午" : "下午";
        String accompanyText = needAccompany ? "需要家属陪同" : "老人暂不需要陪同";
        return "已通知女儿李敏：" + date + " " + periodCn + " 前往" + hospitalName + deptName + "复诊（" + accompanyText + "）";
    }
}
