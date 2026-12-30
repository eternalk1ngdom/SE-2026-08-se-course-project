package com.silveragent.appointment.tool;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 模拟工具1：医院与科室口语模糊匹配及复诊材料清单查询工具
 * 负责人：李彝杰（后续可替换为 MyBatis-Plus 查询 hospital_dept 与 hospital_alias 表）
 */
public interface HospitalMatchTool {

    MatchResult matchHospitalAndDept(String rawHospital, String rawDept);

    List<String> getRequiredMaterials(String hospitalName, String deptName);

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    class MatchResult {
        /** 是否与数据库标准名称完全精确匹配 */
        private boolean exactMatch;
        /** 命中的标准医院名（若唯一或首个候选） */
        private String standardHospital;
        /** 命中的标准科室名（若唯一或首个候选） */
        private String standardDept;
        /** 供老人反问确认的候选项（最多3项），格式如“市第一人民医院 - 心血管内科” */
        private List<String> candidates;
    }
}
