package com.office.ai.llm;

import java.util.ArrayList;
import java.util.List;

import lombok.Data;

/**
 * 模型调用结果。
 */
@Data
public class LlmChatResponse {

    private String content;

    private List<LlmToolCall> toolCalls = new ArrayList<>();

    private int promptTokens;

    private int completionTokens;

    public int totalTokens() {
        return promptTokens + completionTokens;
    }
}
