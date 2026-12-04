package com.office.ai.llm;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.office.ai.config.AiProperties;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

/**
 * LangChain 模型客户端代理（AI 部分改为 Python LangChain 框架）。
 *
 * <p>原手写 OpenAI 协议直连实现已删除，本类只负责 HTTP 调用 Python 服务
 * {@code POST /v1/chat}（LangChain ChatOpenAI 承载协议适配），请求/响应契约
 * 与 {@link LlmChatRequest}/{@link LlmChatResponse} 字段严格一致。</p>
 *
 * <p>超时控制与重试语义自原实现移植：连接 5s / 读取 60s；失败重试 maxRetries 次
 * （指数退避）；重试耗尽统一转业务错误码 2007，模型返回内容非法转 2008（不重试），
 * 不向上抛出底层网络异常。</p>
 */
@Component
public class LangChainLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(LangChainLlmClient.class);

    private final AiProperties properties;

    private final ObjectMapper objectMapper;

    private final RestClient restClient;

    public LangChainLlmClient(AiProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()));
        factory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMs()));
        this.restClient = RestClient.builder()
                .baseUrl(trimTrailingSlash(properties.getServiceUrl()))
                .requestFactory(factory)
                .build();
    }

    @Override
    public boolean isAvailable() {
        return properties.isModelReady();
    }

    @Override
    public String modelName() {
        return properties.getModel();
    }

    @Override
    public LlmChatResponse chat(LlmChatRequest request) {
        if (!isAvailable()) {
            throw new BusinessException(ResultCode.AI_UNAVAILABLE);
        }

        Map<String, Object> body = buildBody(request);
        int attempts = Math.max(1, properties.getMaxRetries() + 1);
        Exception lastError = null;

        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                String response = restClient.post()
                        .uri("/v1/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Internal-Token", properties.getInternalToken())
                        .body(body)
                        .retrieve()
                        .body(String.class);
                return parse(response);
            } catch (ResourceAccessException e) {
                // 连接/读取超时
                lastError = e;
                log.warn("模型调用超时（第 {}/{} 次）：{}", attempt, attempts, e.getMessage());
            } catch (RestClientResponseException e) {
                lastError = e;
                log.warn("模型调用失败（第 {}/{} 次）：HTTP {} {}", attempt, attempts,
                        e.getStatusCode().value(), abbreviate(e.getResponseBodyAsString()));
                // 4xx 中除限流外不重试，直接失败
                if (e.getStatusCode().is4xxClientError() && e.getStatusCode().value() != 429) {
                    break;
                }
            } catch (BusinessException e) {
                // 内容非法（2008）直接上抛由上层降级，不当作网络错误重试
                throw e;
            } catch (Exception e) {
                lastError = e;
                log.warn("模型调用异常（第 {}/{} 次）：{}", attempt, attempts, e.getMessage());
                break;
            }
            sleepQuietly(400L * attempt);
        }

        log.error("模型服务不可用，已重试 {} 次", attempts, lastError);
        throw new BusinessException(ResultCode.AI_UNAVAILABLE);
    }

    /** 请求体与 Python 侧 ChatRequestModel 契约对齐（字段名为 Java DTO 原名） */
    private Map<String, Object> buildBody(LlmChatRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("messages", toMessagePayload(request.getMessages()));
        if (!request.getTools().isEmpty()) {
            List<Map<String, Object>> tools = new ArrayList<>();
            for (LlmToolDefinition definition : request.getTools()) {
                Map<String, Object> tool = new LinkedHashMap<>();
                tool.put("name", definition.getName());
                tool.put("description", definition.getDescription());
                tool.put("parameters", definition.getParameters());
                tools.add(tool);
            }
            body.put("tools", tools);
        }
        body.put("jsonMode", request.isJsonMode());
        if (request.getTemperature() != null) {
            body.put("temperature", request.getTemperature());
        }
        if (request.getMaxTokens() != null) {
            body.put("maxTokens", request.getMaxTokens());
        }
        return body;
    }

    private List<Map<String, Object>> toMessagePayload(List<LlmMessage> messages) {
        List<Map<String, Object>> payload = new ArrayList<>();
        for (LlmMessage message : messages) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("role", message.getRole());
            item.put("content", message.getContent() == null ? "" : message.getContent());
            if (LlmMessage.TOOL.equals(message.getRole())) {
                item.put("toolCallId", message.getToolCallId());
                item.put("toolName", message.getToolName());
            } else if (!message.getToolCalls().isEmpty()) {
                List<Map<String, Object>> calls = new ArrayList<>();
                for (LlmToolCall call : message.getToolCalls()) {
                    Map<String, Object> callItem = new LinkedHashMap<>();
                    callItem.put("id", call.getId());
                    callItem.put("name", call.getName());
                    callItem.put("arguments", call.getArguments());
                    calls.add(callItem);
                }
                item.put("toolCalls", calls);
            }
            payload.add(item);
        }
        return payload;
    }

    /** 响应解析：与 Python 侧 ChatResponseModel 契约对齐 */
    private LlmChatResponse parse(String response) {
        if (!StringUtils.hasText(response)) {
            throw new BusinessException(ResultCode.MODEL_OUTPUT_INVALID, "模型未返回内容");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(response);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.MODEL_OUTPUT_INVALID, "模型返回内容不是合法 JSON");
        }
        if (!root.has("content") && !root.has("toolCalls")) {
            throw new BusinessException(ResultCode.MODEL_OUTPUT_INVALID, "模型未返回有效结果");
        }
        LlmChatResponse result = new LlmChatResponse();
        JsonNode content = root.get("content");
        result.setContent(content == null || content.isNull() ? null : content.asText());
        JsonNode toolCalls = root.path("toolCalls");
        if (toolCalls.isArray()) {
            for (JsonNode call : toolCalls) {
                LlmToolCall toolCall = new LlmToolCall();
                toolCall.setId(call.path("id").asText(null));
                toolCall.setName(call.path("name").asText(null));
                toolCall.setArguments(call.path("arguments").asText("{}"));
                result.getToolCalls().add(toolCall);
            }
        }
        result.setPromptTokens(root.path("promptTokens").asInt(0));
        result.setCompletionTokens(root.path("completionTokens").asInt(0));
        return result;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String abbreviate(String text) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        return text.length() <= 300 ? text : text.substring(0, 300) + "...";
    }

    private String trimTrailingSlash(String url) {
        return url != null && url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
