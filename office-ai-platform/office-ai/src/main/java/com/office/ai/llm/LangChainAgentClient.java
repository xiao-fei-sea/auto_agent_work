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
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.office.ai.config.AiProperties;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

/**
 * LangChain Agent 循环客户端（AI 部分改为 Python LangChain 框架）。
 *
 * <p>原 Java 手写 Function Calling 多轮循环已删除，工具循环由 Python 服务
 * {@code POST /v1/agent}（LangChain create_agent + ModelCallLimitMiddleware）承载；
 * 模型决定调用工具时由 Python 回调 {@code InternalToolController} 在后端执行
 * （授权与留痕仍在后端）。单次 HTTP 覆盖整轮循环，<b>不重试</b>——
 * 循环内工具可能产生副作用，重放有重复执行风险，失败统一转 2007 走离线降级。</p>
 */
@Component
public class LangChainAgentClient {

    private static final Logger log = LoggerFactory.getLogger(LangChainAgentClient.class);

    private final AiProperties properties;

    private final ObjectMapper objectMapper;

    private final RestClient restClient;

    public LangChainAgentClient(AiProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()));
        // 整轮循环（多轮模型调用 + 工具执行）共用一个 HTTP 请求，读超时独立配置
        factory.setReadTimeout(Duration.ofMillis(properties.getAgentTimeoutMs()));
        this.restClient = RestClient.builder()
                .baseUrl(trimTrailingSlash(properties.getServiceUrl()))
                .requestFactory(factory)
                .build();
    }

    /**
     * 执行一次带工具的 Agent 循环。
     *
     * @param messages       完整消息列表（system 首条 + 历史 + 当前用户消息）
     * @param tools          按 Agent 分组过滤后的工具定义
     * @param toolContext    可信身份上下文（由后端构造，Python 原样回传）
     * @param maxRounds      最大模型调用轮数
     * @return 最终回复与 token 统计
     * @throws BusinessException 模型服务不可用或返回非法时抛出 2007/2008
     */
    public AgentReply agent(List<LlmMessage> messages, List<LlmToolDefinition> tools,
                            Object toolContext, int maxRounds) {
        if (!properties.isModelReady()) {
            throw new BusinessException(ResultCode.AI_UNAVAILABLE);
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("messages", toMessagePayload(messages));
        body.put("tools", toToolPayload(tools));
        body.put("toolContext", toolContext);
        body.put("maxRounds", maxRounds);

        try {
            String response = restClient.post()
                    .uri("/v1/agent")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Internal-Token", properties.getInternalToken())
                    .body(body)
                    .retrieve()
                    .body(String.class);
            return parse(response);
        } catch (ResourceAccessException e) {
            log.error("Agent 循环调用超时/不可达：{}", e.getMessage());
            throw new BusinessException(ResultCode.AI_UNAVAILABLE);
        } catch (RestClientResponseException e) {
            log.error("Agent 循环调用失败：HTTP {} {}", e.getStatusCode().value(),
                    abbreviate(e.getResponseBodyAsString()));
            throw new BusinessException(ResultCode.AI_UNAVAILABLE);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Agent 循环调用异常：{}", e.getMessage());
            throw new BusinessException(ResultCode.AI_UNAVAILABLE);
        }
    }

    private List<Map<String, Object>> toMessagePayload(List<LlmMessage> messages) {
        List<Map<String, Object>> payload = new ArrayList<>();
        for (LlmMessage message : messages) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("role", message.getRole());
            item.put("content", message.getContent() == null ? "" : message.getContent());
            payload.add(item);
        }
        return payload;
    }

    private List<Map<String, Object>> toToolPayload(List<LlmToolDefinition> tools) {
        List<Map<String, Object>> payload = new ArrayList<>();
        for (LlmToolDefinition definition : tools) {
            Map<String, Object> tool = new LinkedHashMap<>();
            tool.put("name", definition.getName());
            tool.put("description", definition.getDescription());
            tool.put("parameters", definition.getParameters());
            payload.add(tool);
        }
        return payload;
    }

    private AgentReply parse(String response) {
        if (response == null || response.isBlank()) {
            throw new BusinessException(ResultCode.MODEL_OUTPUT_INVALID, "Agent 未返回内容");
        }
        try {
            JsonNode root = objectMapper.readTree(response);
            AgentReply reply = new AgentReply(
                    root.path("content").asText(""),
                    root.path("promptTokens").asInt(0) + root.path("completionTokens").asInt(0),
                    root.path("roundsExceeded").asBoolean(false));
            if (reply.content().isBlank() && !reply.roundsExceeded()) {
                throw new BusinessException(ResultCode.MODEL_OUTPUT_INVALID, "Agent 未返回有效结果");
            }
            return reply;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ResultCode.MODEL_OUTPUT_INVALID, "Agent 返回内容不是合法 JSON");
        }
    }

    private String abbreviate(String text) {
        return text == null ? "" : (text.length() <= 300 ? text : text.substring(0, 300) + "...");
    }

    private String trimTrailingSlash(String url) {
        return url != null && url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** Agent 循环回复：content、累计 token、是否触发轮数上限 */
    public record AgentReply(String content, int tokens, boolean roundsExceeded) {
    }
}
