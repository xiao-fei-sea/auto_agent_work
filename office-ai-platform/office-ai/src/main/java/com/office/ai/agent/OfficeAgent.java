package com.office.ai.agent;

/**
 * 办公 Agent 抽象接口（W4.1.1）。
 *
 * <p>每个业务域（任务、日程、文件、通知、复核）实现一个 Agent，
 * 由 {@code AgentRegistry} 按类型注册，由执行器按计划步骤调度。
 * 实现类不得自行解析用户身份，身份一律从 {@link AgentContext#getToolContext()} 获取。</p>
 */
public interface OfficeAgent {

    /**
     * Agent 类型标识，取值见 {@code AgentType}（TASK / CALENDAR / FILE / NOTIFICATION / REVIEWER）。
     */
    String getAgentType();

    /**
     * 执行单个步骤。
     *
     * @param context 步骤执行上下文
     * @return 执行结果，包含是否成功、提示信息、输出数据与是否需要人工确认
     */
    AgentResult execute(AgentContext context);
}
