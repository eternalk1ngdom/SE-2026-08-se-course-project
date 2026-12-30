package com.silveragent.agent.controller;

import com.silveragent.agent.dto.*;
import com.silveragent.agent.model.AgentSessionState;
import com.silveragent.agent.service.AgentOrchestratorService;
import com.silveragent.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 复诊事项协同办理智能体对话与状态编排接口（负责人：王骏曦）
 */
@Tag(name = "复诊对话智能体核心接口")
@RestController
@RequestMapping("/api/v1/agent")
@RequiredArgsConstructor
public class AgentController {

    private final AgentOrchestratorService orchestratorService;

    @Operation(summary = "发送对话消息", description = "支持老人自然语言/语音转写输入，单步追问缺失信息、模糊实体确认与异常恢复")
    @PostMapping("/chat")
    public Result<ChatResponse> chat(@Valid @RequestBody ChatRequest request) {
        return Result.ok(orchestratorService.handleChat(request));
    }

    @Operation(summary = "明确确认关键操作", description = "在执行预约提交、创建提醒、发送家属通知前必须通过此接口明确确认")
    @PostMapping("/confirm")
    public Result<ChatResponse> confirm(@Valid @RequestBody ConfirmActionRequest request) {
        return Result.ok(orchestratorService.confirmAction(request));
    }

    @Operation(summary = "修改或重新安排任务计划", description = "支持随时修改医院、科室、日期或家属陪同/提醒/通知偏好")
    @PostMapping("/plan/modify")
    public Result<ChatResponse> modifyPlan(@Valid @RequestBody ModifyPlanRequest request) {
        return Result.ok(orchestratorService.modifyPlan(request));
    }

    @Operation(summary = "取消当前复诊办理任务", description = "温和取消任务并返回引导提示")
    @PostMapping("/cancel")
    public Result<ChatResponse> cancel(@Valid @RequestBody CancelTaskRequest request) {
        return Result.ok(orchestratorService.cancelTask(request));
    }

    @Operation(summary = "查询会话上下文状态", description = "供前端页面刷新或复诊计划页恢复状态")
    @GetMapping("/session/{sessionId}")
    public Result<AgentSessionState> getSession(@PathVariable String sessionId) {
        return Result.ok(orchestratorService.getSession(sessionId));
    }
}
