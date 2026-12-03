package com.office.ai.planner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.office.common.exception.BusinessException;

/**
 * 计划校验器单元测试（W4.2.6）。
 *
 * <p>覆盖 7 项规则与错误码映射，确保模型输出再离谱也不会进入执行阶段。</p>
 */
class PlanValidatorTest {

    private final PlanValidator validator = new PlanValidator();

    private AgentStepPlan step(String id, String agent, String action,
                               List<String> dependsOn, Map<String, Object> params) {
        AgentStepPlan step = new AgentStepPlan();
        step.setStepId(id);
        step.setAgent(agent);
        step.setAction(action);
        step.setDependsOn(new ArrayList<>(dependsOn));
        step.setParams(new LinkedHashMap<>(params));
        return step;
    }

    private AgentPlan plan(AgentStepPlan... steps) {
        AgentPlan plan = new AgentPlan();
        plan.setGoal("单元测试计划");
        plan.setSteps(new ArrayList<>(List.of(steps)));
        return plan;
    }

    private int codeOf(BusinessException e) {
        return e.getCode();
    }

    @Test
    @DisplayName("合法计划通过校验，敏感动作自动补 needConfirm")
    void validPlanPassesAndSensitiveForced() {
        AgentStepPlan task = step("S1", "task", "create_task", List.of(), Map.of("title", "项目评审"));
        AgentStepPlan notify = step("S2", "notification", "send_notification", List.of("S1"),
                Map.of("title", "任务提醒", "content", "项目评审任务已创建"));
        notify.setNeedConfirm(false);

        AgentPlan result = validator.validate(plan(task, notify));

        assertEquals(2, result.getSteps().size());
        assertEquals("TASK", result.getSteps().get(0).getAgent());
        assertEquals("CREATE_TASK", result.getSteps().get(0).getAction());
        assertTrue(result.getSteps().get(1).isNeedConfirm(), "敏感动作必须强制 needConfirm=true");
        assertFalse(result.getSteps().get(0).isNeedConfirm());
    }

    @Test
    @DisplayName("未注册的 Agent 返回 2002")
    void unknownAgentRejected() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> validator.validate(plan(step("S1", "UNKNOWN", "CREATE_TASK", List.of(), Map.of("title", "x")))));
        assertEquals(2002, codeOf(e));
    }

    @Test
    @DisplayName("动作与 Agent 不匹配返回 2001")
    void actionAgentMismatchRejected() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> validator.validate(plan(step("S1", "TASK", "SEND_NOTIFICATION", List.of(),
                        Map.of("title", "x", "content", "y")))));
        assertEquals(2001, codeOf(e));
    }

    @Test
    @DisplayName("未知动作返回 2001")
    void unknownActionRejected() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> validator.validate(plan(step("S1", "TASK", "DELETE_ALL", List.of(), Map.of()))));
        assertEquals(2001, codeOf(e));
    }

    @Test
    @DisplayName("缺少必填参数返回 2001")
    void missingRequiredParamRejected() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> validator.validate(plan(step("S1", "TASK", "CREATE_TASK", List.of(), Map.of()))));
        assertEquals(2001, codeOf(e));
    }

    @Test
    @DisplayName("数值参数非法返回 2001")
    void invalidNumericParamRejected() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> validator.validate(plan(step("S1", "TASK", "UPDATE_TASK", List.of(),
                        Map.of("taskId", "abc")))));
        assertEquals(2001, codeOf(e));
    }

    @Test
    @DisplayName("依赖引用不存在返回 2001")
    void missingDependencyRejected() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> validator.validate(plan(step("S1", "CALENDAR", "QUERY_SCHEDULE", List.of("S9"), Map.of()))));
        assertEquals(2001, codeOf(e));
    }

    @Test
    @DisplayName("步骤依赖自身返回 2001")
    void selfDependencyRejected() {
        BusinessException e = assertThrows(BusinessException.class,
                () -> validator.validate(plan(step("S1", "CALENDAR", "QUERY_SCHEDULE", List.of("S1"), Map.of()))));
        assertEquals(2001, codeOf(e));
    }

    @Test
    @DisplayName("循环依赖返回 2003")
    void circularDependencyRejected() {
        AgentStepPlan first = step("S1", "CALENDAR", "QUERY_SCHEDULE", List.of("S2"), Map.of());
        AgentStepPlan second = step("S2", "CALENDAR", "QUERY_SCHEDULE", List.of("S1"), Map.of());
        BusinessException e = assertThrows(BusinessException.class, () -> validator.validate(plan(first, second)));
        assertEquals(2003, codeOf(e));
    }

    @Test
    @DisplayName("步骤数超过 20 返回 2004")
    void tooManyStepsRejected() {
        List<AgentStepPlan> steps = new ArrayList<>();
        for (int index = 1; index <= 21; index++) {
            steps.add(step("S" + index, "CALENDAR", "QUERY_SCHEDULE", List.of(), Map.of()));
        }
        AgentPlan plan = new AgentPlan();
        plan.setSteps(steps);
        BusinessException e = assertThrows(BusinessException.class, () -> validator.validate(plan));
        assertEquals(2004, codeOf(e));
    }

    @Test
    @DisplayName("空计划与重复步骤编码返回 2001")
    void emptyPlanAndDuplicateStepIdRejected() {
        BusinessException empty = assertThrows(BusinessException.class,
                () -> validator.validate(new AgentPlan()));
        assertEquals(2001, codeOf(empty));

        BusinessException duplicate = assertThrows(BusinessException.class,
                () -> validator.validate(plan(
                        step("S1", "CALENDAR", "QUERY_SCHEDULE", List.of(), Map.of()),
                        step("S1", "CALENDAR", "QUERY_SCHEDULE", List.of(), Map.of()))));
        assertEquals(2001, codeOf(duplicate));
    }

    @Test
    @DisplayName("缺少说明时自动补默认描述")
    void descriptionFilledWithDefault() {
        AgentPlan result = validator.validate(plan(
                step(" S1 ", "calendar", "query_schedule", List.of(), Map.of())));
        assertEquals("S1", result.getSteps().get(0).getStepId());
        assertEquals("CALENDAR QUERY_SCHEDULE", result.getSteps().get(0).getDescription());
    }
}
