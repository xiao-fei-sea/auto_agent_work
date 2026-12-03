package com.office.ai.llm;

import java.util.LinkedHashMap;
import java.util.Map;

import lombok.Data;

/**
 * 提供给模型的工具定义（JSON Schema）。
 */
@Data
public class LlmToolDefinition {

    private String name;

    private String description;

    /** 参数 JSON Schema：{type:object, properties:{...}, required:[...]} */
    private Map<String, Object> parameters = new LinkedHashMap<>();
}
