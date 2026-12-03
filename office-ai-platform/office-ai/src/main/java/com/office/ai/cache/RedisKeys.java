package com.office.ai.cache;

/**
 * Redis 键统一管理（W5.3.4）。
 *
 * <p>所有 AI 模块的缓存键在此集中声明，避免前缀散落各处导致冲突与难以排查；
 * 键格式统一为 {@code agent:<业务>:<标识>}，便于运维按前缀清理与监控。</p>
 */
public final class RedisKeys {

    private RedisKeys() {
    }

    /** 会话短期记忆（30 分钟） */
    public static final String SESSION_MEMORY = "agent:session:";

    /** 执行状态缓存（10 分钟） */
    public static final String EXECUTION_STATUS = "agent:execution:status:";

    /** 执行调度分布式锁 */
    public static final String EXECUTION_LOCK = "agent:execution:lock:";

    public static String sessionMemory(Long sessionId) {
        return SESSION_MEMORY + sessionId;
    }

    public static String executionStatus(Long executionId) {
        return EXECUTION_STATUS + executionId;
    }

    public static String executionLock(Long executionId) {
        return EXECUTION_LOCK + executionId;
    }
}
