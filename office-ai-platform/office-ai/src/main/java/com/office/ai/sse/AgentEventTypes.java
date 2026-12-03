package com.office.ai.sse;

/**
 * SSE 事件类型常量（W6.2.1，五类事件在 W6.2.2 定义载荷）。
 */
public final class AgentEventTypes {

    private AgentEventTypes() {
    }

    /** 计划生成完成 */
    public static final String PLAN = "agent-plan";

    /** 步骤状态变化 */
    public static final String STEP = "agent-step";

    /** 工具调用 */
    public static final String TOOL = "agent-tool";

    /** 进入人工确认 */
    public static final String CONFIRM = "agent-confirm";

    /** 执行结束 */
    public static final String FINISH = "agent-finish";
}
