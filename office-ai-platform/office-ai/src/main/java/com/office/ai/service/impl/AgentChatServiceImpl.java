package com.office.ai.service.impl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.office.ai.dto.ChatDTO;
import com.office.ai.llm.LlmChatRequest;
import com.office.ai.llm.LlmChatResponse;
import com.office.ai.llm.LlmClient;
import com.office.ai.llm.LlmMessage;
import com.office.ai.llm.LlmToolCall;
import com.office.ai.llm.LlmToolDefinition;
import com.office.ai.service.AgentChatService;
import com.office.ai.service.AgentSessionService;
import com.office.ai.support.ChatPrompts;
import com.office.ai.support.JsonUtils;
import com.office.ai.support.OfflineAssistant;
import com.office.ai.support.SessionMemoryStore;
import com.office.ai.support.SessionMemoryStore.MemoryMessage;
import com.office.ai.tool.ToolContext;
import com.office.ai.tool.ToolRegistry;
import com.office.ai.vo.ChatVO;
import com.office.ai.vo.MessageVO;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;

import jakarta.annotation.Resource;

/**
 * AI 对话服务实现（W3.2.3）。
 *
 * <p>模型可用时走 Function Calling 多轮工具交互；未配置密钥或模型返回
 * 2007/2008 时自动降级到 {@link OfflineAssistant}，保证对话链路可用。</p>
 */
@Service
public class AgentChatServiceImpl implements AgentChatService {

    private static final Logger log = LoggerFactory.getLogger(AgentChatServiceImpl.class);

    /** 单轮对话最多进行的模型调用轮数，防止工具循环失控 */
    private static final int MAX_MODEL_ROUNDS = 5;

    /** 携带的历史消息条数上限 */
    private static final int MAX_HISTORY = 20;

    /** 会话标题最大长度 */
    private static final int MAX_TITLE = 20;

    @Resource
    private AgentSessionService sessionService;

    @Resource
    private ToolRegistry toolRegistry;

    @Resource
    private LlmClient llmClient;

    @Resource
    private OfflineAssistant offlineAssistant;

    @Resource
    private SessionMemoryStore memoryStore;

    @Override
    public ChatVO chat(ChatDTO dto) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        String content = dto.getMessage().trim();
        Long sessionId = dto.getSessionId();
        if (sessionId == null) {
            sessionId = sessionService.create(titleOf(content)).getId();
        } else {
            sessionService.requireOwned(sessionId);
        }

        List<MemoryMessage> history = loadHistory(sessionId);
        sessionService.saveMessage(sessionId, "USER", content, estimateTokens(content));
        memoryStore.append(sessionId, "user", content);

        ToolContext context = buildContext(loginUser, sessionId);
        ChatVO vo = new ChatVO();
        vo.setSessionId(sessionId);

        int tokens;
        if (llmClient.isAvailable()) {
            try {
                ModelReply reply = chatWithModel(content, history, context);
                vo.setReply(reply.content());
                vo.setModelName(llmClient.modelName());
                vo.setOffline(false);
                tokens = reply.tokens();
            } catch (BusinessException e) {
                if (e.getCode() != ResultCode.AI_UNAVAILABLE.getCode()
                        && e.getCode() != ResultCode.MODEL_OUTPUT_INVALID.getCode()) {
                    throw e;
                }
                log.warn("模型不可用，降级离线规则引擎：{}", e.getMessage());
                vo.setReply(offlineAssistant.reply(content, context));
                vo.setOffline(true);
                tokens = estimateTokens(vo.getReply());
            }
        } else {
            vo.setReply(offlineAssistant.reply(content, context));
            vo.setOffline(true);
            tokens = estimateTokens(vo.getReply());
        }
        if (vo.isOffline()) {
            vo.setModelName("rules-engine");
        }

        Long messageId = sessionService.saveMessage(sessionId, "ASSISTANT", vo.getReply(), tokens);
        memoryStore.append(sessionId, "assistant", vo.getReply());
        vo.setMessageId(messageId);
        return vo;
    }

    /** 优先读 Redis 会话记忆，未命中时回源数据库并回填 */
    private List<MemoryMessage> loadHistory(Long sessionId) {
        List<MemoryMessage> cached = memoryStore.load(sessionId);
        if (!cached.isEmpty()) {
            return cached;
        }
        List<MessageVO> messages = sessionService.messages(sessionId);
        int from = Math.max(0, messages.size() - MAX_HISTORY);
        List<MemoryMessage> history = messages.subList(from, messages.size()).stream()
                .filter(message -> StringUtils.hasText(message.getContent()))
                .map(message -> new MemoryMessage(message.getRole().toLowerCase(), message.getContent()))
                .toList();
        memoryStore.backfill(sessionId, history);
        return history;
    }

    /** 模型分支：最多 5 轮工具交互 */
    private ModelReply chatWithModel(String content, List<MemoryMessage> history, ToolContext context) {
        List<LlmMessage> messages = new ArrayList<>();
        messages.add(LlmMessage.system(ChatPrompts.SYSTEM));
        int from = Math.max(0, history.size() - MAX_HISTORY);
        for (MemoryMessage message : history.subList(from, history.size())) {
            if (StringUtils.hasText(message.content())) {
                messages.add(new LlmMessage(message.role(), message.content()));
            }
        }
        messages.add(LlmMessage.user(content));

        List<LlmToolDefinition> tools = toolRegistry.definitions("CHAT");
        int tokens = 0;
        for (int round = 0; round < MAX_MODEL_ROUNDS; round++) {
            LlmChatRequest request = new LlmChatRequest();
            request.setMessages(messages);
            request.setTools(tools);
            LlmChatResponse response = llmClient.chat(request);
            tokens += response.totalTokens();

            if (response.getToolCalls().isEmpty()) {
                String reply = StringUtils.hasText(response.getContent())
                        ? response.getContent().trim() : "抱歉，我暂时无法回答这个问题。";
                return new ModelReply(reply, tokens);
            }
            LlmMessage assistant = LlmMessage.assistant(response.getContent());
            assistant.setToolCalls(response.getToolCalls());
            messages.add(assistant);
            for (LlmToolCall toolCall : response.getToolCalls()) {
                messages.add(LlmMessage.tool(toolCall.getId(), toolCall.getName(),
                        executeTool(context, toolCall)));
            }
        }
        return new ModelReply("本次请求涉及的操作较多，已超出单轮对话处理上限，请拆分后再试。", tokens);
    }

    /** 执行模型发起的工具调用，失败以 JSON 结果回传，避免中断对话 */
    private String executeTool(ToolContext context, LlmToolCall toolCall) {
        Map<String, Object> args = new LinkedHashMap<>(JsonUtils.toMap(toolCall.getArguments()));
        try {
            return JsonUtils.toJson(toolRegistry.execute("CHAT", context, toolCall.getName(), args));
        } catch (BusinessException e) {
            log.warn("工具 {} 执行失败：{}", toolCall.getName(), e.getMessage());
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("success", false);
            error.put("error", e.getMessage());
            return JsonUtils.toJson(error);
        }
    }

    /** 由可信登录上下文构造工具上下文，禁止从请求参数取身份 */
    private ToolContext buildContext(LoginUser loginUser, Long sessionId) {
        ToolContext context = new ToolContext();
        context.setUserId(loginUser.getId());
        context.setUsername(loginUser.getUsername());
        context.setDeptId(loginUser.getDeptId());
        context.setRoles(loginUser.getRoles());
        context.setPermissions(loginUser.getPermissions());
        context.setExecutionId(0L);
        context.setAgentType("CHAT");
        context.setSessionId(sessionId);
        return context;
    }

    private String titleOf(String content) {
        String title = content.length() <= MAX_TITLE ? content : content.substring(0, MAX_TITLE);
        return title.replaceAll("\\s+", " ").trim();
    }

    /** 离线模式缺少 usage，按字符数粗估 token（中文约 2 字符 1 token） */
    private int estimateTokens(String text) {
        return text == null ? 1 : Math.max(1, text.length() / 2);
    }

    /** 模型回复与 token 统计 */
    private record ModelReply(String content, int tokens) {
    }
}
