package com.office.ai.agent;

/**
 * 执行/步骤状态枚举（W4.1.4）。
 *
 * <p>执行主表与步骤表共用同一套状态，合法流转由 {@link AgentStateMachine} 控制。</p>
 */
public enum ExecutionStatus {

    /** 待执行（执行创建或步骤新建） */
    PENDING,
    /** 执行中 */
    RUNNING,
    /** 成功（终态） */
    SUCCESS,
    /** 失败 */
    FAILED,
    /** 等待人工确认 */
    WAITING_CONFIRM,
    /** 已取消（终态） */
    CANCELLED,
    /** 已跳过（终态，依赖失败后不阻塞整体） */
    SKIPPED,
    /** 重试中 */
    RETRYING;

    /** 是否终态（不可再流转） */
    public boolean isTerminal() {
        return this == SUCCESS || this == CANCELLED || this == SKIPPED;
    }

    /** 按名称解析，未知返回 null */
    public static ExecutionStatus of(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        for (ExecutionStatus status : values()) {
            if (status.name().equalsIgnoreCase(name.trim())) {
                return status;
            }
        }
        return null;
    }
}
