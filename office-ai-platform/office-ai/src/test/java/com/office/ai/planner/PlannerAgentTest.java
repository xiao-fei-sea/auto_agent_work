package com.office.ai.planner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.office.ai.llm.LlmChatResponse;
import com.office.ai.llm.LlmClient;

/**
 * 计划生成器单元测试（W4.2.6）。
 *
 * <p>重点验证降级链路：模型不可用或输出非法时，必须自动回落规则规划器，
 * 保证无密钥环境仍可演示完整执行流程。</p>
 */
class PlannerAgentTest {

    private PlannerAgent newPlanner(LlmClient llmClient) {
        PlannerAgent planner = new PlannerAgent();
        ReflectionTestUtils.setField(planner, "llmClient", llmClient);
        ReflectionTestUtils.setField(planner, "ruleBasedPlanner", new RuleBasedPlanner());
        return planner;
    }

    private LlmChatResponse response(String content) {
        LlmChatResponse response = new LlmChatResponse();
        response.setContent(content);
        return response;
    }

    @Test
    @DisplayName("模型不可用时使用规则规划器")
    void fallbackWhenModelUnavailable() {
        LlmClient llmClient = mock(LlmClient.class);
        when(llmClient.isAvailable()).thenReturn(false);

        AgentPlan plan = newPlanner(llmClient).plan("帮我创建任务 项目评审 负责人张三 本周五截止");

        assertNotNull(plan);
        assertEquals("CREATE_TASK", plan.getSteps().get(0).getAction());
        assertEquals("REVIEWER", plan.getSteps().get(plan.getSteps().size() - 1).getAgent());
    }

    @Test
    @DisplayName("模型输出非法 JSON 时重试后降级规则规划器")
    void fallbackWhenModelOutputInvalid() {
        LlmClient llmClient = mock(LlmClient.class);
        when(llmClient.isAvailable()).thenReturn(true);
        when(llmClient.chat(any())).thenReturn(response("抱歉，我无法生成计划"));

        AgentPlan plan = newPlanner(llmClient).plan("安排会议 项目评审会 明天下午3点 地点3楼会议室");

        assertEquals("CALENDAR", plan.getSteps().get(0).getAgent());
        assertEquals("CREATE_SCHEDULE", plan.getSteps().get(0).getAction());
    }

    @Test
    @DisplayName("模型返回带代码块围栏的合法 JSON 可正常解析")
    void parseFencedJson() {
        LlmClient llmClient = mock(LlmClient.class);
        when(llmClient.isAvailable()).thenReturn(true);
        when(llmClient.chat(any())).thenReturn(response("```json\n"
                + "{\"goal\":\"创建任务\",\"steps\":[{\"stepId\":\"S1\",\"agent\":\"TASK\","
                + "\"action\":\"CREATE_TASK\",\"description\":\"创建任务\",\"dependsOn\":[],"
                + "\"params\":{\"title\":\"项目评审\"},\"needConfirm\":false}]}\n```"));

        AgentPlan plan = newPlanner(llmClient).plan("帮我创建任务 项目评审");

        assertEquals("创建任务", plan.getGoal());
        assertEquals(1, plan.getSteps().size());
        assertEquals("项目评审", plan.getSteps().get(0).getParams().get("title"));
        assertFalse(plan.getSteps().get(0).isNeedConfirm());
    }

    @Test
    @DisplayName("模型返回空内容时降级规则规划器")
    void fallbackWhenModelReturnsBlank() {
        LlmClient llmClient = mock(LlmClient.class);
        when(llmClient.isAvailable()).thenReturn(true);
        when(llmClient.chat(any())).thenReturn(response("   "));

        AgentPlan plan = newPlanner(llmClient).plan("通知张三 明天上午10点开会");

        assertTrue(plan.getSteps().get(0).isNeedConfirm());
        assertEquals("SEND_NOTIFICATION", plan.getSteps().get(0).getAction());
    }
}
