package com.office.ai.llm;

import java.util.ArrayList;
import java.util.List;

import lombok.Data;

/**
 * 模型调用请求。
 */
@Data
public class LlmChatRequest {

    private List<LlmMessage> messages = new ArrayList<>();

    private List<LlmToolDefinition> tools = new ArrayList<>();

    /** 是否要求返回 JSON 对象（结构化输出） */
    private boolean jsonMode = false;

    /** 覆盖默认温度，null 使用全局配置 */
    private Double temperature;

    /** 覆盖默认最大 token，null 使用全局配置 */
    private Integer maxTokens;
}
