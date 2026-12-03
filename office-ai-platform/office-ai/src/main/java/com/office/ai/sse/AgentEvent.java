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
}
