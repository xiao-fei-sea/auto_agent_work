package com.office.ai.agent;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Agent 类型枚举与合法动作集合（W4.1.3）。
 *
 * <p>与 {@link ActionType} 的 agentType 字段保持一致；计划校验器用
 * {@link #supports(ActionType)} 判定「action 与 Agent 是否匹配」。</p>
 */
public enum AgentType {

    TASK,
    CALENDAR,
    FILE,
    NOTIFICATION,
    REVIEWER;

    private Set<ActionType> actions;

    /** 本 Agent 允许的动作集合（只读） */
    public Set<ActionType> actions() {
        if (actions == null) {
            Set<ActionType> set = new LinkedHashSet<>();
            for (ActionType action : ActionType.values()) {
                if (name().equals(action.getAgentType())) {
                    set.add(action);
                }
            }
            actions = Collections.unmodifiableSet(set);
        }
        return actions;
    }

    /** 是否允许指定动作 */
    public boolean supports(ActionType action) {
        return action != null && actions().contains(action);
    }

    /** 按名称解析，未知返回 null（错误码由调用方决定） */
    public static AgentType of(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        for (AgentType type : values()) {
            if (type.name().equalsIgnoreCase(name.trim())) {
                return type;
            }
        }
        return null;
    }
}
