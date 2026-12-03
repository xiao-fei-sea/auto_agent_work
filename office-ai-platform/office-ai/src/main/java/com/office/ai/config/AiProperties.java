package com.office.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * 模型服务配置（W3.1.2）。
 *
 * <p>兼容 OpenAI API 的模型服务统一通过环境变量注入，密钥不落仓库：
 * {@code AI_ENABLED} / {@code AI_BASE_URL} / {@code AI_API_KEY} / {@code AI_MODEL}。</p>
 *
 * <p>未配置密钥时自动降级为本地规则引擎（离线模式），保证功能链路可演示、
 * 系统在无外网环境下仍可运行。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {

    /** 是否启用真实模型调用；未配置密钥时即使为 true 也会降级 */
    private boolean enabled = false;

    /** OpenAI 兼容服务地址，如 https://api.deepseek.com/v1 */
    private String baseUrl = "https://api.openai.com/v1";

    /** 密钥，仅从环境变量读取 */
    private String apiKey;

    /** 模型名称 */
    private String model = "gpt-4o-mini";

    /** 温度，按开发计划固定 0.2，降低规划随机性 */
    private double temperature = 0.2;

    /** 单次响应最大 token 数 */
    private int maxTokens = 2000;

    /** 连接超时（毫秒） */
    private int connectTimeoutMs = 5000;

    /** 读取超时（毫秒） */
    private int readTimeoutMs = 60000;

    /** 失败重试次数（不含首次） */
    private int maxRetries = 2;

    /** 单个步骤（含工具调用）执行超时（毫秒），W5.4.2 支持 AGENT_TOOL_TIMEOUT_MS 覆盖 */
    private int toolTimeoutMs = 30000;

    /**
     * 真实模型是否可用：开关打开且配置了密钥。
     */
    public boolean isModelReady() {
        return enabled && apiKey != null && !apiKey.isBlank();
    }
}
