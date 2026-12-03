package com.office.ai.mq;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import lombok.Data;

/**
 * 异步执行链路消息体（W5.1.3）。
 *
 * <p>统一以 JSON 字符串投递，避免跨版本序列化兼容问题；字段含义：</p>
 * <ul>
 *   <li>{@code type}：PLAN（生成计划）/ EXECUTE（执行或推进步骤）；</li>
 *   <li>{@code executionId}：执行主表 ID，消费端以此加载执行记录；</li>
 *   <li>{@code stepCode}：步骤编码，EXECUTE 消息为空表示按 DAG 推进整轮；</li>
 *   <li>{@code attempt}：已投递次数，从 0 开始，重试前自增；</li>
 *   <li>{@code messageId}：消息唯一标识，便于日志串联。</li>
 * </ul>
 */
@Data
public class AgentMqMessage {

    /** 计划生成消息 */
    public static final String TYPE_PLAN = "PLAN";

    /** 步骤执行/推进消息 */
    public static final String TYPE_EXECUTE = "EXECUTE";

    private String messageId;

    private String type;

    private Long executionId;

    private String stepCode;

    /** 已投递次数（首次为 0） */
    private int attempt;

    private String createdAt;

    public AgentMqMessage() {
    }

    public AgentMqMessage(String type, Long executionId, String stepCode) {
        this.messageId = UUID.randomUUID().toString().replace("-", "");
        this.type = type;
        this.executionId = executionId;
        this.stepCode = stepCode;
        this.attempt = 0;
        this.createdAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    /** 重试投递前的副本：次数 +1，messageId 保持不变便于追踪 */
    public AgentMqMessage nextAttempt() {
        AgentMqMessage next = new AgentMqMessage();
        next.setMessageId(messageId);
        next.setType(type);
        next.setExecutionId(executionId);
        next.setStepCode(stepCode);
        next.setAttempt(attempt + 1);
        next.setCreatedAt(createdAt);
        return next;
    }
}
