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
 * 兼容 OpenAI API 的模型客户端（W3.1.2 / W3.1.4）。
 *
 * <p>Spring AI 1.x 与 Spring Boot 3 的版本线兼容性验证结论见
 * {@code docs/10-AI模型验证报告.md}；本项目按风险的降级预案（开发计划第 13 节），
 * 使用 Spring 6 {@code RestClient} 直连 OpenAI 兼容接口，避免额外传递依赖。</p>
 *
 * <p>超时控制：连接 5s / 读取 60s；失败重试 2 次（指数退避）；
 * 重试耗尽后统一转业务错误码 2007，不向上抛出底层网络异常。</p>
 */
@Component
public class OpenAiCompatibleLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleLlmClient.class);

    private final AiProperties properties;

    private final ObjectMapper objectMapper;

    private final RestClient restClient;

    public OpenAiCompatibleLlmClient(AiProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()));
        factory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMs()));
        this.restClient = RestClient.builder()
                .baseUrl(trimTrailingSlash(properties.getBaseUrl()))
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
                        .uri("/chat/completions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + properties.getApiKey())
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
                // 模型返回 200 但内容非法（2008），直接上抛由上层降级，不当作网络错误重试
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

    private Map<String, Object> buildBody(LlmChatRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.getModel());
        body.put("temperature", request.getTemperature() == null
                ? properties.getTemperature() : request.getTemperature());
        body.put("max_tokens", request.getMaxTokens() == null
                ? properties.getMaxTokens() : request.getMaxTokens());
        body.put("messages", toMessagePayload(request.getMessages()));
        if (!request.getTools().isEmpty()) {
            List<Map<String, Object>> tools = new ArrayList<>();
            for (LlmToolDefinition definition : request.getTools()) {
                Map<String, Object> function = new LinkedHashMap<>();
                function.put("name", definition.getName());
                function.put("description", definition.getDescription());
                function.put("parameters", definition.getParameters());
                tools.add(Map.of("type", "function", "function", function));
            }
            body.put("tools", tools);
            body.put("tool_choice", "auto");
        }
        if (request.isJsonMode()) {
            body.put("response_format", Map.of("type", "json_object"));
        }
        return body;
    }

    private List<Map<String, Object>> toMessagePayload(List<LlmMessage> messages) {
        List<Map<String, Object>> payload = new ArrayList<>();
        for (LlmMessage message : messages) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("role", message.getRole());
            if (LlmMessage.TOOL.equals(message.getRole())) {
                item.put("tool_call_id", message.getToolCallId());
                item.put("content", message.getContent());
            } else if (!message.getToolCalls().isEmpty()) {
                item.put("content", message.getContent());
                List<Map<String, Object>> calls = new ArrayList<>();
                for (LlmToolCall call : message.getToolCalls()) {
                    calls.add(Map.of(
                            "id", call.getId(),
                            "type", "function",
                            "function", Map.of("name", call.getName(), "arguments", call.getArguments())));
                }
                item.put("tool_calls", calls);
            } else {
                item.put("content", message.getContent() == null ? "" : message.getContent());
            }
            payload.add(item);
        }
        return payload;
    }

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
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            throw new BusinessException(ResultCode.MODEL_OUTPUT_INVALID, "模型未返回有效结果");
        }
        JsonNode message = choices.get(0).path("message");
        LlmChatResponse result = new LlmChatResponse();
        result.setContent(message.path("content").asText(null));
        JsonNode toolCalls = message.path("tool_calls");
        if (toolCalls.isArray()) {
            for (JsonNode call : toolCalls) {
                LlmToolCall toolCall = new LlmToolCall();
                toolCall.setId(call.path("id").asText());
                toolCall.setName(call.path("function").path("name").asText());
                toolCall.setArguments(call.path("function").path("arguments").asText("{}"));
                result.getToolCalls().add(toolCall);
            }
        }
        JsonNode usage = root.path("usage");
        result.setPromptTokens(usage.path("prompt_tokens").asInt(0));
        result.setCompletionTokens(usage.path("completion_tokens").asInt(0));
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
