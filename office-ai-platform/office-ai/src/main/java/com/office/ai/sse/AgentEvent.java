package com.office.ai.sse;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import lombok.Data;

/**
 * 执行过程 SSE 事件（W6.2.1）。
 *
 * <p>统一承载计划、步骤、工具、确认、结束五类事件；eventId 由发布器按执行自增，
 * 客户端可用 Last-Event-ID 续传。extras 承载事件类型特有的附加字段
 * （如结束事件的步骤计数与耗时）。</p>
 */
@Data
public class AgentEvent {

    /** 事件自增 ID（同一执行内单调递增，用于续传去重） */
    private Long eventId;

    private Long executionId;

    /** agent-plan / agent-step / agent-tool / agent-confirm / agent-finish */
    private String eventType;

    private String agentType;

    private String stepId;

    private String status;

    private String message;

    private LocalDateTime timestamp;

    /** 事件附加字段 */
    private Map<String, Object> extras = new LinkedHashMap<>();

    public AgentEvent() {
    }

    public AgentEvent(Long executionId, String eventType) {
        this.executionId = executionId;
        this.eventType = eventType;
        this.timestamp = LocalDateTime.now();
    }

    // ---------------- 五类事件统一构造（W6.2.2，字段与《03-接口设计》6.3 一致） ----------------

    /** 计划生成完成：附计划目标与步骤数 */
    public static AgentEvent plan(Long executionId, String goal, int stepCount) {
        AgentEvent event = new AgentEvent(executionId, AgentEventTypes.PLAN);
        event.setStatus("READY");
        event.setMessage("执行计划已生成，共 " + stepCount + " 个步骤");
        event.getExtras().put("goal", goal);
        event.getExtras().put("stepCount", stepCount);
        return event;
    }

    /** 步骤状态变化 */
    public static AgentEvent step(Long executionId, String agentType, String stepId,
                                  String status, String message) {
        AgentEvent event = new AgentEvent(executionId, AgentEventTypes.STEP);
        event.setAgentType(agentType);
        event.setStepId(stepId);
        event.setStatus(status);
        event.setMessage(message);
        return event;
    }

    /** 工具调用：附工具名与耗时 */
    public static AgentEvent tool(Long executionId, String agentType, String stepId,
                                  String toolName, String status, long durationMs, String message) {
        AgentEvent event = new AgentEvent(executionId, AgentEventTypes.TOOL);
        event.setAgentType(agentType);
        event.setStepId(stepId);
        event.setStatus(status);
        event.setMessage(message);
        event.getExtras().put("toolName", toolName);
        event.getExtras().put("duration", durationMs);
        return event;
    }

    /** 进入人工确认：附确认类型 */
    public static AgentEvent confirm(Long executionId, String stepId, String confirmType, String message) {
        AgentEvent event = new AgentEvent(executionId, AgentEventTypes.CONFIRM);
        event.setStepId(stepId);
        event.setStatus("WAITING_CONFIRM");
        event.setMessage(message);
        event.getExtras().put("confirmType", confirmType);
        return event;
    }

    /** 执行结束：附步骤计数、总耗时与最终结果 */
    public static AgentEvent finish(Long executionId, String status, int totalSteps, int successSteps,
                                    int failedSteps, long durationMs, String message, String finalResult) {
        AgentEvent event = new AgentEvent(executionId, AgentEventTypes.FINISH);
        event.setStatus(status);
        event.setMessage(message);
        event.getExtras().put("totalSteps", totalSteps);
        event.getExtras().put("successSteps", successSteps);
        event.getExtras().put("failedSteps", failedSteps);
        event.getExtras().put("duration", durationMs);
        event.getExtras().put("finalResult", finalResult);
        return event;
    }
}
