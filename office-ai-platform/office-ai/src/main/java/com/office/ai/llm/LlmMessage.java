package com.office.ai.llm;

import java.util.ArrayList;
import java.util.List;

import lombok.Data;

/**
 * 模型消息（W3.1）。
 *
 * <p>role 取值 system / user / assistant / tool；tool 消息需携带 {@code toolCallId}。</p>
 */
@Data
public class LlmMessage {

    public static final String SYSTEM = "system";
    public static final String USER = "user";
    public static final String ASSISTANT = "assistant";
    public static final String TOOL = "tool";

    private String role;

    private String content;

    /** assistant 消息中的工具调用请求 */
    private List<LlmToolCall> toolCalls = new ArrayList<>();

    /** tool 消息对应的调用 ID */
    private String toolCallId;

    /** tool 消息对应的工具名称（仅内部记录） */
    private String toolName;

    public LlmMessage() {
    }

    public LlmMessage(String role, String content) {
        this.role = role;
        this.content = content;
    }

    public static LlmMessage system(String content) {
        return new LlmMessage(SYSTEM, content);
    }

    public static LlmMessage user(String content) {
        return new LlmMessage(USER, content);
    }

    public static LlmMessage assistant(String content) {
        return new LlmMessage(ASSISTANT, content);
    }

    public static LlmMessage tool(String toolCallId, String toolName, String content) {
        LlmMessage message = new LlmMessage(TOOL, content);
        message.setToolCallId(toolCallId);
        message.setToolName(toolName);
        return message;
    }
}
