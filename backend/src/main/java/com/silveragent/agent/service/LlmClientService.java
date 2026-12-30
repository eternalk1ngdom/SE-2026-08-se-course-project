package com.silveragent.agent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.silveragent.agent.config.AiProperties;
import com.silveragent.agent.dto.NluResult;
import com.silveragent.agent.enums.UserIntent;
import com.silveragent.agent.model.AgentSessionState;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 大模型与本地规则双模式语义解析客户端
 * - api 模式：通过 RestClient 调用 OpenAI 兼容大模型抽取结构化槽位 JSON，超时或异常时自动降级到本地规则解析
 * - mock 模式：零外网/零费用依赖，直接通过确定性中文口语规则完成意图、医院/科室、相对日期与偏好抽取
 */
@Slf4j
@Service
public class LlmClientService {

    private static final Pattern ISO_DATE_PATTERN = Pattern.compile("(20\\d{2})[-年/.](\\d{1,2})[-月/.](\\d{1,2})日?");
    private static final Pattern MONTH_DAY_PATTERN = Pattern.compile("(\\d{1,2})月(\\d{1,2})[日号]?");

    private static final List<String> HOSPITAL_PATTERNS = List.of(
            "市第一人民医院", "市中心医院", "第一医院", "市一院", "市一", "一院", "中心医院", "市中心"
    );
    private static final List<String> DEPT_PATTERNS = List.of(
            "心血管内科", "内分泌科", "呼吸内科", "神经内科", "心内科", "心脏科", "骨科",
            "心脏", "高血压", "血压", "糖尿病", "血糖", "腿疼", "腰疼", "关节", "咳嗽", "哮喘", "头晕"
    );

    private final AiProperties aiProperties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public LlmClientService(AiProperties aiProperties, ObjectMapper objectMapper) {
        this.aiProperties = aiProperties;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.create();
    }

    public NluResult parseUserMessage(String message, AgentSessionState session) {
        if ("api".equalsIgnoreCase(aiProperties.getMode())
                && aiProperties.getApiKey() != null
                && !aiProperties.getApiKey().isBlank()) {
            try {
                NluResult apiResult = callOpenAiCompatibleApi(message, session);
                if (apiResult != null) {
                    return apiResult;
                }
            } catch (Exception ex) {
                log.warn("大模型 API 调用失败，自动降级为本地规则解析: {}", ex.getMessage());
            }
        }
        return parseWithLocalRules(message, session);
    }

    private NluResult callOpenAiCompatibleApi(String message, AgentSessionState session) throws Exception {
        String systemPrompt = "你是老年复诊助手的语义槽位解析器，只返回合法 JSON，不要输出多余说明。"
                + "今天日期是 " + LocalDate.now() + "。当前正在追问字段：" + session.getCurrentAskingSlot() + "。"
                + "JSON字段：intent(NORMAL_BOOKING/CONFIRM_YES/CONFIRM_NO/MODIFY_PLAN/CANCEL_TASK/REQUEST_HUMAN),"
                + "rawHospital, rawDept, expectedDate(YYYY-MM-DD或null), timePeriod(MORNING/AFTERNOON或null),"
                + "acceptOtherDate(bool或null), needAccompany(bool或null), needTravelRemind(bool或null), needNotifyFamily(bool或null)。";

        Map<String, Object> body = Map.of(
                "model", aiProperties.getModel(),
                "temperature", 0.1,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", message)
                )
        );

        String endpoint = aiProperties.getBaseUrl().replaceAll("/+$", "") + "/v1/chat/completions";
        String rawResponse = restClient.post()
                .uri(endpoint)
                .header("Authorization", "Bearer " + aiProperties.getApiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        JsonNode root = objectMapper.readTree(rawResponse);
        String content = root.path("choices").path(0).path("message").path("content").asText();
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return objectMapper.readValue(content.substring(start, end + 1), NluResult.class);
        }
        return null;
    }

    public NluResult parseWithLocalRules(String message, AgentSessionState session) {
        String text = message == null ? "" : message.trim();
        NluResult.NluResultBuilder builder = NluResult.builder();

        // 1. 识别取消、人工帮助、确认、修改等高频意图
        if (containsAny(text, "取消整个", "取消办理", "不办了", "取消任务", "不去了", "全部取消")) {
            return builder.intent(UserIntent.CANCEL_TASK).build();
        }
        if (containsAny(text, "人工帮助", "找人工", "联系客服", "人工服务", "不会操作")) {
            return builder.intent(UserIntent.REQUEST_HUMAN).build();
        }

        UserIntent intent = UserIntent.NORMAL_BOOKING;
        if (containsAny(text, "改医院", "换医院", "改日期", "换一天", "改时间", "重新安排", "换去", "改成")) {
            intent = UserIntent.MODIFY_PLAN;
            builder.userChangedHospitalOrDate(true);
        } else if (isPureAffirmative(text)) {
            intent = UserIntent.CONFIRM_YES;
        } else if (isPureNegative(text)) {
            intent = UserIntent.CONFIRM_NO;
        }
        builder.intent(intent);

        // 2. 抽取医院与科室（支持标准名及口语别名）
        for (String h : HOSPITAL_PATTERNS) {
            if (text.contains(h)) {
                builder.rawHospital(h);
                break;
            }
        }
        for (String d : DEPT_PATTERNS) {
            if (text.contains(d)) {
                builder.rawDept(d);
                break;
            }
        }

        // 3. 抽取相对日期或明确日期
        LocalDate parsedDate = parseChineseDate(text, LocalDate.now());
        if (parsedDate != null) {
            builder.expectedDate(parsedDate);
        }
        if (containsAny(text, "下午", "午后")) {
            builder.timePeriod("AFTERNOON");
        } else if (containsAny(text, "上午", "早上", "一早")) {
            builder.timePeriod("MORNING");
        }

        // 4. 抽取句内显式表达的 4 个协作偏好
        if (containsAny(text, "不接受改期", "不接受其他日期", "只要这天", "只能这天")) {
            builder.acceptOtherDate(false);
        } else if (containsAny(text, "接受改期", "接受其他日期", "其他日期也行", "改天也行", "都可以")) {
            builder.acceptOtherDate(true);
        }

        if (containsAny(text, "不需要陪同", "不用陪", "自己去就行", "不用家属陪")) {
            builder.needAccompany(false);
        } else if (containsAny(text, "需要陪同", "家属陪同", "女儿陪", "儿子陪", "陪我去")) {
            builder.needAccompany(true);
        }

        if (containsAny(text, "不需要提醒", "不用提醒", "不用出发提醒")) {
            builder.needTravelRemind(false);
        } else if (containsAny(text, "提醒我", "出发前提醒", "出行提醒", "需要提醒")) {
            builder.needTravelRemind(true);
        }

        if (containsAny(text, "不通知家属", "不用通知", "别告诉女儿", "别告诉家人")) {
            builder.needNotifyFamily(false);
        } else if (containsAny(text, "告诉女儿", "通知女儿", "告诉儿子", "通知家属", "告诉家人")) {
            builder.needNotifyFamily(true);
        }

        // 5. 若用户是在直接回答“当前正在追问的是/否问题”，将简短回答映射到该槽位
        String asking = session != null ? session.getCurrentAskingSlot() : null;
        if (asking != null) {
            Boolean yesNo = resolveYesNoAnswer(text);
            if (yesNo != null) {
                switch (asking) {
                    case "acceptOtherDate" -> builder.acceptOtherDate(yesNo);
                    case "needAccompany" -> builder.needAccompany(yesNo);
                    case "needTravelRemind" -> builder.needTravelRemind(yesNo);
                    case "needNotifyFamily" -> builder.needNotifyFamily(yesNo);
                    default -> {
                    }
                }
            }
        }

        return builder.build();
    }

    public LocalDate parseChineseDate(String text, LocalDate today) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Matcher iso = ISO_DATE_PATTERN.matcher(text);
        if (iso.find()) {
            int y = Integer.parseInt(iso.group(1));
            int m = Integer.parseInt(iso.group(2));
            int d = Integer.parseInt(iso.group(3));
            return LocalDate.of(y, m, d);
        }
        Matcher md = MONTH_DAY_PATTERN.matcher(text);
        if (md.find()) {
            int m = Integer.parseInt(md.group(1));
            int d = Integer.parseInt(md.group(2));
            LocalDate candidate = LocalDate.of(today.getYear(), m, d);
            return candidate.isBefore(today) ? candidate.plusYears(1) : candidate;
        }
        if (text.contains("大后天")) {
            return today.plusDays(3);
        }
        if (text.contains("后天")) {
            return today.plusDays(2);
        }
        if (text.contains("明天")) {
            return today.plusDays(1);
        }
        if (text.contains("今天")) {
            return today;
        }
        // 处理“下周一”~“下周日”
        Map<String, DayOfWeek> weekMap = Map.of(
                "周一", DayOfWeek.MONDAY, "周二", DayOfWeek.TUESDAY, "周三", DayOfWeek.WEDNESDAY,
                "周四", DayOfWeek.THURSDAY, "周五", DayOfWeek.FRIDAY, "周六", DayOfWeek.SATURDAY,
                "周日", DayOfWeek.SUNDAY
        );
        for (Map.Entry<String, DayOfWeek> entry : weekMap.entrySet()) {
            if (text.contains("下" + entry.getKey())) {
                LocalDate nextMonday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
                return nextMonday.with(TemporalAdjusters.nextOrSame(entry.getValue()));
            }
            if (text.contains(entry.getKey())) {
                return today.with(TemporalAdjusters.next(entry.getValue()));
            }
        }
        return null;
    }

    private boolean isPureAffirmative(String text) {
        return containsAny(text, "是的", "对的", "好的", "就去这里", "确认", "可以", "行", "要的", "需要", "同意");
    }

    private boolean isPureNegative(String text) {
        return containsAny(text, "不是", "不要", "不用", "不需要", "不行", "不接受", "暂不", "重新说");
    }

    private Boolean resolveYesNoAnswer(String text) {
        if (containsAny(text, "不需要", "不用", "不接受", "不要", "不通知", "不是", "不行", "否")) {
            return false;
        }
        if (containsAny(text, "需要", "要", "接受", "好的", "可以", "是的", "行", "通知", "对")) {
            return true;
        }
        return null;
    }

    private boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) {
            if (text.contains(kw)) {
                return true;
            }
        }
        return false;
    }
}
