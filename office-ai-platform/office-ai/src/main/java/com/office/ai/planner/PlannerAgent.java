package com.office.ai.planner;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.ai.llm.LlmChatRequest;
import com.office.ai.llm.LlmChatResponse;
import com.office.ai.llm.LlmClient;
import com.office.ai.llm.LlmMessage;
import com.office.ai.support.JsonUtils;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

import jakarta.annotation.Resource;

/**
 * 计划生成器（W4.2.4）。
 *
 * <p>有密钥时调用模型（JSON 模式，最多解析 2 次）；模型不可用、调用失败或输出非法时
 * 自动降级 {@link RuleBasedPlanner}，保证无密钥环境也能完整演示执行链路。
 * 生成结果不在此处校验，由 {@code PlanValidator} 统一校验。</p>
 */
@Component
public class PlannerAgent {

    private static final Logger log = LoggerFactory.getLogger(PlannerAgent.class);

    /** 解析失败后的最大尝试次数 */
    private static final int MAX_ATTEMPTS = 2;

    @Resource
    private LlmClient llmClient;

    @Resource
    private RuleBasedPlanner ruleBasedPlanner;

    /**
     * 生成执行计划。
     *
     * @throws BusinessException 需求为空（2001）；真实模型与规则引擎均无法生成计划时抛出
     */
    public AgentPlan plan(String userRequest) {
        if (!StringUtils.hasText(userRequest)) {
            throw new BusinessException(ResultCode.PLAN_INVALID, "用户需求不能为空，无法生成执行计划");
        }
        if (llmClient.isAvailable()) {
            try {
                AgentPlan plan = planByModel(userRequest.trim());
                if (plan != null && plan.getSteps() != null && !plan.getSteps().isEmpty()) {
                    return plan;
                }
                log.warn("模型返回的执行计划为空，降级规则规划器");
            } catch (BusinessException e) {
                log.warn("模型规划失败（{}: {}），降级规则规划器", e.getCode(), e.getMessage());
            } catch (Exception e) {
                log.warn("模型规划异常，降级规则规划器：{}", e.getMessage(), e);
            }
        }
        return ruleBasedPlanner.plan(userRequest.trim());
    }

    /** 调用模型生成计划，解析失败重试一次 */
    private AgentPlan planByModel(String userRequest) {
        LlmChatRequest request = new LlmChatRequest();
        request.setJsonMode(true);
        request.setTemperature(0.1);
        request.getMessages().add(LlmMessage.system(PlannerPrompt.SYSTEM_PROMPT));
        request.getMessages().add(LlmMessage.user(userRequest));

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            LlmChatResponse response = llmClient.chat(request);
            String content = stripFence(response == null ? null : response.getContent());
            if (!StringUtils.hasText(content)) {
                log.warn("模型第 {} 次返回空计划内容", attempt);
                continue;
            }
            try {
                AgentPlan plan = JsonUtils.fromJson(content, AgentPlan.class);
                if (plan != null && plan.getSteps() != null && !plan.getSteps().isEmpty()) {
                    return plan;
                }
                log.warn("模型第 {} 次返回计划无步骤", attempt);
            } catch (Exception e) {
                log.warn("模型第 {} 次计划 JSON 解析失败：{}", attempt, e.getMessage());
            }
        }
        throw new BusinessException(ResultCode.MODEL_OUTPUT_INVALID, "模型未返回合法的执行计划 JSON");
    }

    /** 去掉模型可能附加的 markdown 代码块围栏 */
    private String stripFence(String content) {
        if (content == null) {
            return null;
        }
        String text = content.trim();
        if (!text.startsWith("```")) {
            return text;
        }
        int firstLineEnd = text.indexOf('\n');
        if (firstLineEnd < 0) {
            return text.replace("```", "").trim();
        }
        text = text.substring(firstLineEnd + 1);
        int end = text.lastIndexOf("```");
        if (end >= 0) {
            text = text.substring(0, end);
        }
        return text.trim();
    }
}
