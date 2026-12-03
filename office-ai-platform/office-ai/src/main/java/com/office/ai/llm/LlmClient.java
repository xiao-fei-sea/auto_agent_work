package com.office.ai.llm;

/**
 * 模型调用抽象（W3.1）。
 *
 * <p>实现类负责协议适配、超时与重试；上层 Planner / 对话服务只依赖本接口，
 * 未配置密钥时 {@link #isAvailable()} 返回 false，业务侧自动降级到本地规则引擎。</p>
 */
public interface LlmClient {

    /** 真实模型是否可用（开关打开且密钥已配置） */
    boolean isAvailable();

    /** 当前使用的模型名称 */
    String modelName();

    /**
     * 发起一次模型调用。
     *
     * @throws com.office.common.exception.BusinessException 模型不可用或多次重试仍失败时抛出 2007
     */
    LlmChatResponse chat(LlmChatRequest request);
}
