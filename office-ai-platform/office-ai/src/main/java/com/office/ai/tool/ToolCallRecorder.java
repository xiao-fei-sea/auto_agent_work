package com.office.ai.tool;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.office.ai.entity.AgentToolCall;
import com.office.ai.mapper.AgentToolCallMapper;
import com.office.ai.sse.AgentEvent;
import com.office.ai.sse.AgentEventPublisher;
import com.office.ai.support.JsonUtils;

import jakarta.annotation.Resource;

/**
 * 工具调用记录（W3.3.6）。
 *
 * <p>调用前后输出脱敏日志，并落库 {@code agent_tool_call}，为执行中心展示
 * 与实验统计提供数据；参数中的手机号、密码、证件号等字段统一脱敏。</p>
 */
@Component
public class ToolCallRecorder {

    private static final Logger log = LoggerFactory.getLogger(ToolCallRecorder.class);

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "phone", "mobile", "password", "pwd", "idcard", "token", "secret", "email");

    private static final int MAX_TEXT = 2000;

    @Resource
    private AgentToolCallMapper toolCallMapper;

    @Resource
    private AgentEventPublisher eventPublisher;

    /** 执行前后脱敏日志 */
    public void logBefore(String agentType, String toolName, Map<String, Object> args) {
        log.info("工具调用开始 agent={} tool={} args={}", agentType, toolName, mask(args));
    }

    public void logAfter(String agentType, String toolName, String status, long duration) {
        log.info("工具调用结束 agent={} tool={} status={} duration={}ms", agentType, toolName, status, duration);
    }

    /**
     * 落库一次工具调用。
     */
    public void record(ToolContext context, String toolName, Map<String, Object> args,
                       Map<String, Object> response, String status, long duration, String errorMessage) {
        logBefore(context.getAgentType(), toolName, args);
        logAfter(context.getAgentType(), toolName, status, duration);

        AgentToolCall record = new AgentToolCall();
        record.setExecutionId(context.getExecutionId() == null ? 0L : context.getExecutionId());
        record.setStepId(context.getStepId());
        record.setAgentType(context.getAgentType());
        record.setToolName(toolName);
        record.setRequestParams(truncate(JsonUtils.toJson(mask(args))));
        record.setResponseData(truncate(JsonUtils.toJson(response)));
        record.setStatus(status);
        record.setDuration(duration);
        record.setErrorMessage(truncate(errorMessage));
        try {
            toolCallMapper.insert(record);
        } catch (Exception e) {
            // 记录失败不影响业务执行
            log.warn("工具调用记录落库失败：{}", e.getMessage());
        }

        // 推送工具调用事件（W6.2.3）：仅多 Agent 执行（非对话）且已有执行 ID 时推送
        if (context.getExecutionId() != null && context.getExecutionId() > 0) {
            eventPublisher.publish(AgentEvent.tool(context.getExecutionId(), context.getAgentType(),
                    context.getStepCode(), toolName, status, duration, errorMessage));
        }
    }

    /** 参数脱敏：敏感键替换为 ***，超长文本截断 */
    public static Map<String, Object> mask(Map<String, Object> args) {
        Map<String, Object> masked = new LinkedHashMap<>();
        if (args == null) {
            return masked;
        }
        args.forEach((key, value) -> {
            if (value instanceof String text && SENSITIVE_KEYS.contains(key.toLowerCase())) {
                masked.put(key, maskText(text));
            } else {
                masked.put(key, value);
            }
        });
        return masked;
    }

    private static String maskText(String text) {
        if (text.length() <= 4) {
            return "***";
        }
        return text.substring(0, 2) + "***" + text.substring(text.length() - 2);
    }

    private static String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT) + "...(truncated)";
    }
}
