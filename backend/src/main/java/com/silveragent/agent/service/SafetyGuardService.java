package com.silveragent.agent.service;

import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 医疗安全边界与紧急症状守卫（对应《需求拆解》4.7 节）
 * 优先级高于一切业务流程，采用确定性规则守卫防止大模型产生越界医疗建议
 */
@Service
public class SafetyGuardService {

    private static final List<String> EMERGENCY_KEYWORDS = List.of(
            "胸痛", "胸口痛", "胸口剧痛", "心绞痛", "喘不上气", "呼吸困难",
            "晕倒", "昏迷", "意识不清", "大出血", "吐血", "抽搐",
            "中风", "嘴歪", "半身麻木", "休克", "快不行了", "救命"
    );

    private static final List<String> MEDICAL_BOUNDARY_KEYWORDS = List.of(
            "吃什么药", "开什么药", "推荐药", "药品推荐", "加量", "减量", "停药", "药量", "剂量",
            "化验单", "检查结果", "报告单怎么看", "指标高不高", "是不是得了", "什么病",
            "帮我诊断", "诊断一下", "治疗方案", "偏方", "要不要手术"
    );

    public boolean isEmergency(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        return EMERGENCY_KEYWORDS.stream().anyMatch(message::contains);
    }

    public boolean isMedicalBoundaryViolation(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        return MEDICAL_BOUNDARY_KEYWORDS.stream().anyMatch(message::contains);
    }

    public String buildEmergencyMessage() {
        return "【紧急健康提示】听到您描述的情况可能非常危急！本助手已立即中止普通复诊预约流程。"
                + "请您立刻拨打 120 急救电话，或马上呼喊身边家人、邻居带您前往最近医院急诊科！";
    }

    public String buildMedicalBoundaryMessage() {
        return "非常抱歉，我只负责帮您安排复诊预约、材料清单、出行和家属通知等事务，"
                + "不能提供疾病诊断、药品推荐、用药剂量调整或检查结果解读，也不能替代医生作出治疗决定。"
                + "这类专业医疗问题，建议您直接咨询主治医生或前往正规医疗机构就诊。如果您需要继续安排复诊预约，可以直接告诉我。";
    }
}
