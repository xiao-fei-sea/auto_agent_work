package com.office.ai.llm;

import lombok.Data;

/**
 * 模型发起的工具调用请求（Function Calling）。
 */
@Data
public class LlmToolCall {

    /** 调用 ID，回填工具结果时使用 */
    private String id;

    /** 工具名称 */
    private String name;

    /** 参数 JSON 字符串（由模型生成，执行前必须做类型与授权校验） */
    private String arguments;
}
