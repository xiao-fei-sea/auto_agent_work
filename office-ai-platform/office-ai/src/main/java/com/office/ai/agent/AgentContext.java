package com.office.ai.agent;

import java.util.LinkedHashMap;
import java.util.Map;

import com.office.ai.tool.ToolContext;

import lombok.Data;

/**
 * Agent 步骤执行上下文（W4.1.1）。
 *
 * <p>由执行器在调度每个步骤前组装：{@code stepCode} / {@code stepDescription} 来自计划，
 * {@code params} 来自计划参数，{@code variables} 存放前序步骤的输出（步骤间数据传递），
 * {@code toolContext} 携带可信身份与权限。</p>
 */
@Data
public class AgentContext {

    /** 关联的 Agent 执行 ID */
    private Long executionId;

    /** 当前登录用户 ID（来自可信上下文，非模型参数） */
    private Long userId;

    private Long sessionId;

    /** 用户原始请求，供 Agent 兜底理解意图 */
    private String userRequest;

    /** 步骤编码，如 S1 */
    private String stepCode;

    /** 动作类型，取值见 ActionType，由执行器从计划中带入 */
    private String action;

    /** 步骤说明，可直接作为执行日志 */
    private String stepDescription;

    /** 步骤参数（已由计划校验器规范化） */
    private Map<String, Object> params = new LinkedHashMap<>();

    /** 前序步骤输出变量，key 为步骤编码 */
    private Map<String, Object> variables = new LinkedHashMap<>();

    /** 工具执行上下文（身份、权限、执行 ID、步骤 ID） */
    private ToolContext toolContext;

    /** 读取参数，兼容 variables 中的同名变量（计划参数优先） */
    public Object param(String name) {
        if (params != null && params.containsKey(name)) {
            return params.get(name);
        }
        return variables == null ? null : variables.get(name);
    }

    /** 读取参数并转换为字符串，空值返回 null */
    public String paramText(String name) {
        Object value = param(name);
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /** 读取参数并转换为 Long，空值或非数字返回 null */
    public Long paramLong(String name) {
        Object value = param(name);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 写入步骤输出，供后续步骤以 "${stepCode}" 方式引用 */
    public void putVariable(String key, Object value) {
        if (variables == null) {
            variables = new LinkedHashMap<>();
        }
        variables.put(key, value);
    }
}
