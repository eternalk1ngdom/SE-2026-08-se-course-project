package com.silveragent.agent.model;

import com.silveragent.agent.dto.ChatResponse;
import com.silveragent.agent.enums.AgentStage;
import com.silveragent.appointment.tool.AppointmentQueryTool;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 复诊对话会话状态上下文（由确定性状态机管理）
 */
@Data
public class AgentSessionState {

    private String sessionId;
    private Long elderId;
    private AgentStage stage = AgentStage.IDLE;

    // 7 项核心与协同槽位
    private String rawHospital;
    private String rawDept;
    private String standardHospital;
    private String standardDept;
    private boolean entityConfirmed = false;
    private List<String> pendingCandidates = new ArrayList<>();

    private LocalDate expectedDate;
    private String selectedPeriod = "MORNING";
    private String selectedPeriodLabel = "上午 09:00-09:30";
    private Boolean acceptOtherDate;
    private Boolean needAccompany;
    private Boolean needTravelRemind;
    private Boolean needNotifyFamily;

    /** 当前正在追问的单个槽位名（确保一次只问一个主要问题） */
    private String currentAskingSlot;

    /** 异常恢复时的备选号源列表（号源已满或日程冲突时提供给用户挑选） */
    private List<AppointmentQueryTool.SlotOption> pendingAlternativeSlots = new ArrayList<>();

    // 工具计算结果与办结凭证
    private List<String> requiredMaterials = new ArrayList<>();
    private String suggestedDepartTime;
    private String travelFriendlyTips;
    private String authorizedFamilyDisplay;
    private List<ChatResponse.TaskPlanStep> taskPlan = new ArrayList<>();
    private ChatResponse.ConfirmCard pendingConfirmCard;
    private String bookingNo;
    private ChatResponse.SummaryCard summaryCard;
}
