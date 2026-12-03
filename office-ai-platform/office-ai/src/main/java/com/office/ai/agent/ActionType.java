package com.office.ai.agent;

import lombok.Getter;

/**
 * Agent 可执行动作白名单（W4.1.3）。
 *
 * <p>每个动作绑定所属 Agent 类型、实际调用的工具名、是否敏感以及敏感确认类型。
 * 计划校验器据此判定「action 与 Agent 是否匹配」并强制敏感动作标记 needConfirm。</p>
 */
@Getter
public enum ActionType {

    CREATE_TASK("TASK", "createTask", false, ""),
    UPDATE_TASK("TASK", "updateTask", false, ""),
    ASSIGN_TASK("TASK", "assignTask", false, ""),
    QUERY_TASK("TASK", "queryTask", false, ""),

    CREATE_SCHEDULE("CALENDAR", "createSchedule", false, ""),
    QUERY_SCHEDULE("CALENDAR", "querySchedule", false, ""),
    CANCEL_SCHEDULE("CALENDAR", "cancelSchedule", true, "CANCEL_SCHEDULE"),

    SEARCH_FILE("FILE", "searchFile", false, ""),
    SUMMARIZE_FILE("FILE", "summarizeFile", false, ""),

    SEND_NOTIFICATION("NOTIFICATION", "sendNotification", true, "SEND_NOTIFICATION"),

    /** 结果复核：不直接调用工具，由 REVIEWER Agent 汇总前序步骤结果 */
    VERIFY_RESULT("REVIEWER", "", false, "");

    /** 所属 Agent 类型 */
    private final String agentType;

    /** 对应工具名，空表示不调用工具 */
    private final String toolName;

    /** 是否敏感操作（必须人工确认） */
    private final boolean sensitive;

    /** 敏感操作确认类型 */
    private final String confirmType;

    ActionType(String agentType, String toolName, boolean sensitive, String confirmType) {
        this.agentType = agentType;
        this.toolName = toolName;
        this.sensitive = sensitive;
        this.confirmType = confirmType;
    }

    /** 按名称解析，未知返回 null（由校验器统一报错，避免枚举内部抛业务异常） */
    public static ActionType of(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        for (ActionType action : values()) {
            if (action.name().equalsIgnoreCase(name.trim())) {
                return action;
            }
        }
        return null;
    }

    /** 按工具名反查动作，未知返回 null */
    public static ActionType ofTool(String toolName) {
        if (toolName == null || toolName.isBlank()) {
            return null;
        }
        for (ActionType action : values()) {
            if (action.toolName.equals(toolName)) {
                return action;
            }
        }
        return null;
    }
}
