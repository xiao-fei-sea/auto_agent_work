package com.office.ai.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.office.ai.config.AiProperties;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.sun.net.httpserver.HttpServer;

/**
 * LangChain 模型代理客户端单元测试（commit 6）。
 *
 * <p>用 JDK 内置 {@link HttpServer} 起本地桩替代真实网关，零新增测试依赖；
 * 覆盖成功解析、5xx 重试、4xx 快速失败、非法响应转 2008、未配置密钥直接 2007
 * ——语义自原 OpenAiCompatibleLlmClient 测试预期移植。</p>
 */
class LangChainLlmClientTest {

    private HttpServer server;

    private int port;

    /** 桩返回的 HTTP 状态码 */
    private volatile int statusCode = 200;

    /** 桩返回的响应体 */
    private volatile String responseBody = "";

    /** 首次请求返回 503、后续返回 200（验证重试） */
    private volatile boolean failFirst = false;

    private final AtomicInteger requestCount = new AtomicInteger();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat", exchange -> {
            int count = requestCount.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            int status = statusCode;
            String body = responseBody;
            if (failFirst && count == 1) {
                status = 503;
                body = "{\"detail\":\"上游暂不可用\"}";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json;charset=UTF-8");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        port = server.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private LangChainLlmClient newClient(boolean enabled, String apiKey, int maxRetries) {
        AiProperties properties = new AiProperties();
        properties.setEnabled(enabled);
        properties.setApiKey(apiKey);
        properties.setServiceUrl("http://127.0.0.1:" + port);
        properties.setInternalToken("test-token");
        properties.setConnectTimeoutMs(1000);
        properties.setReadTimeoutMs(2000);
        properties.setMaxRetries(maxRetries);
        return new LangChainLlmClient(properties, new ObjectMapper());
    }

    private LlmChatRequest request() {
        LlmChatRequest request = new LlmChatRequest();
        request.getMessages().add(LlmMessage.user("你好"));
        return request;
    }

    @Test
    @DisplayName("200 正常响应解析 content、toolCalls 与 token")
    void parsesSuccessfulResponse() {
        statusCode = 200;
        responseBody = "{\"content\":\"你好\",\"toolCalls\":[{\"id\":\"call_1\","
                + "\"name\":\"queryTask\",\"arguments\":\"{\\\"id\\\":1}\"}],"
                + "\"promptTokens\":10,\"completionTokens\":5}";

        LlmChatResponse response = newClient(true, "test-key", 0).chat(request());

        assertEquals("你好", response.getContent());
        assertEquals(1, response.getToolCalls().size());
        assertEquals("queryTask", response.getToolCalls().get(0).getName());
        assertEquals(10, response.getPromptTokens());
        assertEquals(15, response.totalTokens());
        assertEquals(1, requestCount.get());
    }

    @Test
    @DisplayName("5xx 触发重试并最终成功")
    void retriesOnServerErrorThenSucceeds() {
        failFirst = true;
        statusCode = 200;
        responseBody = "{\"content\":\"重试成功\",\"toolCalls\":[],"
                + "\"promptTokens\":1,\"completionTokens\":1}";

        LlmChatResponse response = newClient(true, "test-key", 1).chat(request());

        assertEquals("重试成功", response.getContent());
        assertEquals(2, requestCount.get());
    }

    @Test
    @DisplayName("4xx 不重试直接抛 2007")
    void failsFastOnClientError() {
        statusCode = 400;
        responseBody = "{\"detail\":\"请求格式错误\"}";

        BusinessException ex = assertThrows(BusinessException.class,
                () -> newClient(true, "test-key", 2).chat(request()));

        assertEquals(ResultCode.AI_UNAVAILABLE.getCode(), ex.getCode());
        assertEquals(1, requestCount.get(), "4xx 不应重试");
    }

    @Test
    @DisplayName("响应体非法 JSON 抛 2008 且不重试")
    void throwsModelOutputInvalidOnBadJson() {
        statusCode = 200;
        responseBody = "这不是 JSON";

        BusinessException ex = assertThrows(BusinessException.class,
                () -> newClient(true, "test-key", 2).chat(request()));

        assertEquals(ResultCode.MODEL_OUTPUT_INVALID.getCode(), ex.getCode());
        assertEquals(1, requestCount.get(), "2008 不应重试");
    }

    @Test
    @DisplayName("未配置密钥时直接抛 2007 且不发请求")
    void unavailableWithoutApiKey() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> newClient(true, " ", 2).chat(request()));

        assertEquals(ResultCode.AI_UNAVAILABLE.getCode(), ex.getCode());
        assertEquals(0, requestCount.get(), "不可用时不应发起请求");
    }

    @Test
    @DisplayName("开关关闭时 isAvailable 返回 false")
    void unavailableWhenDisabled() {
        LangChainLlmClient client = newClient(false, "test-key", 0);
        assertTrue(!client.isAvailable());
        assertEquals("gpt-4o-mini", client.modelName());
    }
}
