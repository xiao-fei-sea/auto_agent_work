package com.office.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * 模型服务配置（W3.1.2，AI 部分改为 Python LangChain 框架后调整）。
 *
 * <p>模型协议适配与 Agent 工具循环已移交 Python LangChain 服务（office-ai-service），
 * 上游地址 {@code AI_BASE_URL} 与密钥 {@code AI_API_KEY} 由该服务持有；
 * 后端通过 {@code AI_SERVICE_URL} 访问网关，密钥仍作为「模型是否配置」的
 * 离线降级开关（未配置时 {@link #isModelReady()} 返回 false，走本地规则引擎）。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {

    /** 是否启用真实模型调用；未配置密钥时即使为 true 也会降级 */
    private boolean enabled = false;

    /** 密钥（仅作为配置就绪开关，实际调用由 Python 服务持有），仅从环境变量读取 */
    private String apiKey;

    /** 模型名称（会话展示用） */
    private String model = "gpt-4o-mini";

    /** Python LangChain 网关服务地址，如 http://localhost:8090 */
    private String serviceUrl = "http://localhost:8090";

    /** 内部共享令牌：/v1/* 调用与工具回调双向鉴权，须与 Python 侧 AI_INTERNAL_TOKEN 一致 */
    private String internalToken = "";

    /** 连接超时（毫秒） */
    private int connectTimeoutMs = 5000;

    /** 读取超时（毫秒），单次补全调用使用 */
    private int readTimeoutMs = 60000;

    /** 失败重试次数（不含首次），仅用于 /v1/chat 单次补全 */
    private int maxRetries = 2;

    /** Agent 工具循环整体读超时（毫秒），须小于 nginx proxy_read_timeout（300s） */
    private int agentTimeoutMs = 240000;

    /** 单个步骤（含工具调用）执行超时（毫秒），W5.4.2 支持 AGENT_TOOL_TIMEOUT_MS 覆盖 */
    private int toolTimeoutMs = 30000;

    /**
     * 真实模型是否可用：开关打开且配置了密钥。
     */
    public boolean isModelReady() {
        return enabled && apiKey != null && !apiKey.isBlank();
    }
}
