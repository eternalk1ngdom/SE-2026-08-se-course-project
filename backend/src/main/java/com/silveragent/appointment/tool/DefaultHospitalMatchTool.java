package com.silveragent.appointment.tool;

import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 医院/科室模糊匹配工具默认本地实现（与 sql/init.sql 数据保持一致）
 * TODO(李彝杰): 迭代阶段接入 MyBatis-Plus 查询 hospital_dept 与 hospital_alias 表
 */
@Service
public class DefaultHospitalMatchTool implements HospitalMatchTool {

    private static final Map<String, String> HOSPITAL_ALIASES = new LinkedHashMap<>();
    private static final Map<String, String> DEPT_ALIASES = new LinkedHashMap<>();
    private static final Map<String, List<String>> MATERIALS_MAP = new LinkedHashMap<>();

    static {
        HOSPITAL_ALIASES.put("市第一人民医院", "市第一人民医院");
        HOSPITAL_ALIASES.put("一院", "市第一人民医院");
        HOSPITAL_ALIASES.put("市一", "市第一人民医院");
        HOSPITAL_ALIASES.put("市一院", "市第一人民医院");
        HOSPITAL_ALIASES.put("第一医院", "市第一人民医院");
        HOSPITAL_ALIASES.put("市中心医院", "市中心医院");
        HOSPITAL_ALIASES.put("中心医院", "市中心医院");
        HOSPITAL_ALIASES.put("市中心", "市中心医院");

        DEPT_ALIASES.put("心血管内科", "心血管内科");
        DEPT_ALIASES.put("心内科", "心血管内科");
        DEPT_ALIASES.put("心脏科", "心血管内科");
        DEPT_ALIASES.put("心脏", "心血管内科");
        DEPT_ALIASES.put("高血压", "心血管内科");
        DEPT_ALIASES.put("血压", "心血管内科");
        DEPT_ALIASES.put("内分泌科", "内分泌科");
        DEPT_ALIASES.put("糖尿病", "内分泌科");
        DEPT_ALIASES.put("血糖", "内分泌科");
        DEPT_ALIASES.put("骨科", "骨科");
        DEPT_ALIASES.put("腿疼", "骨科");
        DEPT_ALIASES.put("腰疼", "骨科");
        DEPT_ALIASES.put("关节", "骨科");
        DEPT_ALIASES.put("呼吸内科", "呼吸内科");
        DEPT_ALIASES.put("咳嗽", "呼吸内科");
        DEPT_ALIASES.put("哮喘", "呼吸内科");
        DEPT_ALIASES.put("神经内科", "神经内科");
        DEPT_ALIASES.put("头晕", "神经内科");

        MATERIALS_MAP.put("心血管内科", List.of("医保卡/身份证", "既往门诊病历本", "近3个月血压记录本", "正在服用的降压药药盒"));
        MATERIALS_MAP.put("内分泌科", List.of("医保卡/身份证", "既往门诊病历本", "近期空腹血糖监测记录", "胰岛素或降糖药清单"));
        MATERIALS_MAP.put("骨科", List.of("医保卡/身份证", "既往X光片/CT影像胶片", "门诊病历本"));
        MATERIALS_MAP.put("呼吸内科", List.of("医保卡/身份证", "既往肺部CT报告单", "常用吸入剂或止咳药清单"));
        MATERIALS_MAP.put("神经内科", List.of("医保卡/身份证", "既往头颅MRI/CT报告", "门诊病历本", "常用药清单"));
    }

    @Override
    public MatchResult matchHospitalAndDept(String rawHospital, String rawDept) {
        String stdHospital = resolveAlias(rawHospital, HOSPITAL_ALIASES);
        String stdDept = resolveAlias(rawDept, DEPT_ALIASES);

        boolean hospitalExact = rawHospital != null && rawHospital.equals(stdHospital);
        boolean deptExact = rawDept != null && rawDept.equals(stdDept);

        if (hospitalExact && deptExact) {
            return MatchResult.builder()
                    .exactMatch(true)
                    .standardHospital(stdHospital)
                    .standardDept(stdDept)
                    .candidates(List.of(stdHospital + " - " + stdDept))
                    .build();
        }

        List<String> candidates = new ArrayList<>();
        if (stdHospital != null && stdDept != null) {
            candidates.add(stdHospital + " - " + stdDept);
        } else if (stdHospital != null) {
            candidates.add(stdHospital + " - 心血管内科");
            candidates.add(stdHospital + " - 内分泌科");
            candidates.add(stdHospital + " - 骨科");
        } else if (stdDept != null) {
            candidates.add("市第一人民医院 - " + stdDept);
            candidates.add("市中心医院 - " + stdDept);
        } else {
            candidates.add("市第一人民医院 - 心血管内科");
            candidates.add("市第一人民医院 - 内分泌科");
            candidates.add("市中心医院 - 呼吸内科");
        }

        return MatchResult.builder()
                .exactMatch(false)
                .standardHospital(stdHospital)
                .standardDept(stdDept)
                .candidates(candidates)
                .build();
    }

    @Override
    public List<String> getRequiredMaterials(String hospitalName, String deptName) {
        return MATERIALS_MAP.getOrDefault(deptName, List.of("医保卡/身份证", "既往门诊病历本", "近期检查检验报告", "常用药清单"));
    }

    private String resolveAlias(String raw, Map<String, String> aliasMap) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (aliasMap.containsKey(trimmed)) {
            return aliasMap.get(trimmed);
        }
        for (Map.Entry<String, String> entry : aliasMap.entrySet()) {
            if (trimmed.contains(entry.getKey()) || entry.getKey().contains(trimmed)) {
                return entry.getValue();
            }
        }
        return null;
    }
}
