package com.office.ai.planner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.office.common.exception.BusinessException;

/**
 * 规则规划器测试（W7.3.4）。
 *
 * <p>两条实验用例（E09、E12、E21）暴露的句式缺口与「整理会议纪要」误识别为日程的回归，
 * 均在此固化为单元测试，保证离线兜底路径与模型在线时的规划结果结构一致。</p>
 */
class RuleBasedPlannerTest {

    private final RuleBasedPlanner planner = new RuleBasedPlanner();

    @Test
    @DisplayName("「创建一个任务并分配给某人，内容是X」应抽取标题、负责人与截止时间")
    void planTaskWithContentLabel() {
        AgentPlan plan = planner.plan("帮我创建一个任务并分配给张三，内容是整理测试报告，本周四完成");
        assertEquals(2, plan.getSteps().size(), "应只有任务步骤与复核步骤");
        AgentStepPlan task = plan.getSteps().get(0);
        assertEquals("TASK", task.getAgent());
        assertEquals("CREATE_TASK", task.getAction());
        assertEquals("整理测试报告", task.getParams().get("title"));
        assertEquals("张三", task.getParams().get("assigneeName"));
        assertTrue(task.getParams().containsKey("deadline"));
    }

    @Test
    @DisplayName("「安排…项目评审会 邀请某人」应识别为日程并抽取标题与参与人")
    void planScheduleWithHuiNoun() {
        AgentPlan plan = planner.plan("帮我安排周五下午两点 项目评审会 邀请张三参加");
        AgentStepPlan schedule = plan.getSteps().get(0);
        assertEquals("CALENDAR", schedule.getAgent());
        assertEquals("CREATE_SCHEDULE", schedule.getAction());
        assertEquals("项目评审会", schedule.getParams().get("title"));
        assertEquals(List.of("张三"), schedule.getParams().get("memberNames"));
    }

    @Test
    @DisplayName("「安排…周会，并通知某人」应生成日程、通知与复核三个步骤且依赖正确")
    void planScheduleWithNotification() {
        AgentPlan plan = planner.plan("帮我安排周三上午十点 项目周会，并通知张三");
        assertEquals(3, plan.getSteps().size());
        assertEquals("CALENDAR", plan.getSteps().get(0).getAgent());
        assertEquals("NOTIFICATION", plan.getSteps().get(1).getAgent());
        assertTrue(plan.getSteps().get(1).isNeedConfirm());
        assertEquals(List.of("S1"), plan.getSteps().get(1).getDependsOn());
        assertEquals("REVIEWER", plan.getSteps().get(2).getAgent());
    }

    @Test
    @DisplayName("任务与会议混合需求应同时生成任务、日程、通知与复核步骤")
    void planMixedTaskAndSchedule() {
        AgentPlan plan = planner.plan(
                "帮我创建任务 项目评审材料整理 负责人张三 本周五截止，并安排周五下午三点项目评审会，通知张三参加");
        assertEquals(4, plan.getSteps().size());
        assertEquals("TASK", plan.getSteps().get(0).getAgent());
        assertEquals("CALENDAR", plan.getSteps().get(1).getAgent());
        // 日程标题只取日程分句，不应混入任务标题与负责人（W8.3.2 彩排修复）
        assertEquals("项目评审会", plan.getSteps().get(1).getParams().get("title"));
        assertEquals("NOTIFICATION", plan.getSteps().get(2).getAgent());
        assertEquals("REVIEWER", plan.getSteps().get(3).getAgent());
    }

    @Test
    @DisplayName("「创建任务 整理会议纪要」不应被误判为创建日程")
    void planTaskTitleWithMeetingWord() {
        AgentPlan plan = planner.plan("帮我创建任务 整理会议纪要 明天截止");
        assertEquals(2, plan.getSteps().size(), "应只有任务步骤与复核步骤");
        assertEquals("TASK", plan.getSteps().get(0).getAgent());
        assertFalse(plan.getSteps().stream().anyMatch(step -> "CALENDAR".equals(step.getAgent())));
    }

    @Test
    @DisplayName("无法识别的需求抛出 2001 且提示能力范围")
    void planUnrecognizedRequest() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> planner.plan("帮我创建一个不存在的类型的任务并分配给不存在的部门"));
        assertEquals(2001, ex.getCode());
    }
}
