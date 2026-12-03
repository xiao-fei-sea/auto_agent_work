package com.office.ai.tool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lombok.Data;

/**
 * 工具执行上下文（W3.3.2）。
 *
 * <p>用户身份只能从认证上下文或执行记录注入，<b>禁止</b>由模型参数携带。
 * 工具内部做权限判断时使用本对象，异步线程中由 AgentExecutor 负责绑定。</p>
 */
@Data
public class ToolContext {

    private Long userId;

    private String username;

    private Long deptId;

    private List<String> roles;

    private Set<String> permissions;

    /** 关联的 Agent 执行 ID，对话直调时为 0 */
    private Long executionId;

    /** 关联的步骤 ID，可空 */
    private Long stepId;

    /** 关联的步骤编码（计划内 stepCode），用于 SSE 事件与日志串联（W6.2.3） */
    private String stepCode;

    /** 调用方 Agent 类型 */
    private String agentType;

    private Long sessionId;

    /** 步骤输入变量，工具间传递中间结果 */
    private Map<String, Object> variables = new LinkedHashMap<>();
}
