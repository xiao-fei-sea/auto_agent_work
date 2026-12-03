package com.office.ai.planner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.office.common.exception.BusinessException;

/**
 * 规则规划器单元测试（W4.2.6）。
 *
 * <p>无模型密钥时，规则引擎必须能把常见中文需求拆成合法计划，并自动追加复核步骤。</p>
 */
class RuleBasedPlannerTest {

    private final RuleBasedPlanner planner = new RuleBasedPlanner();

    @Test
    @DisplayName("创建任务需求拆分为任务步骤 + 复核步骤")
    void createTaskPlan() {
        AgentPlan plan = planner.plan("帮我创建任务 项目评审 负责人张三 本周五截止");

        assertEquals(2, plan.getSteps().size());
        AgentStepPlan task = plan.getSteps().get(0);
        assertEquals("S1", task.getStepId());
        assertEquals("TASK", task.getAgent());
        assertEquals("CREATE_TASK", task.getAction());
        assertEquals("项目评审", task.getParams().get("title"));
        assertEquals("张三", task.getParams().get("assigneeName"));
        assertTrue(task.getParams().get("deadline") != null);

        AgentStepPlan reviewer = plan.getSteps().get(1);
        assertEquals("REVIEWER", reviewer.getAgent());
        assertEquals("VERIFY_RESULT", reviewer.getAction());
        assertEquals(List.of("S1"), reviewer.getDependsOn());
    }

    @Test
    @DisplayName("创建任务并通知拆分为两步 + 复核，通知需确认")
    void createTaskWithNotificationPlan() {
        AgentPlan plan = planner.plan("给张三创建任务 需求评审 明天截止 并通知张三");

        assertEquals(3, plan.getSteps().size());
        AgentStepPlan notification = plan.getSteps().get(1);
        assertEquals("NOTIFICATION", notification.getAgent());
        assertEquals("SEND_NOTIFICATION", notification.getAction());
        assertTrue(notification.isNeedConfirm(), "通知属于敏感动作");
        assertEquals(List.of("S1"), notification.getDependsOn());
        assertEquals(List.of("张三"), notification.getParams().get("receiverNames"));
    }

    @Test
    @DisplayName("会议需求抽取时间、地点与参与人")
    void createMeetingPlan() {
        AgentPlan plan = planner.plan("安排会议 项目评审会 明天下午3点 地点3楼会议室 参与人张三、李四");

        AgentStepPlan meeting = plan.getSteps().get(0);
        assertEquals("CALENDAR", meeting.getAgent());
        assertEquals("CREATE_SCHEDULE", meeting.getAction());
        assertEquals("项目评审会", meeting.getParams().get("title"));
        assertEquals("3楼会议室", meeting.getParams().get("location"));
        assertEquals(List.of("张三", "李四"), meeting.getParams().get("memberNames"));
        assertEquals(1, meeting.getParams().get("scheduleType"));
    }

    @Test
    @DisplayName("一句话多意图拆分为任务与日程并行步骤（W4.4.6）")
    void multiIntentPlan() {
        AgentPlan plan = planner.plan("安排项目启动会议，并创建项目准备任务，截止本周五");

        assertEquals(3, plan.getSteps().size());
        assertEquals(List.of("TASK", "CALENDAR", "REVIEWER"), plan.getSteps().stream()
                .map(AgentStepPlan::getAgent).toList());
        assertEquals("项目准备", plan.getSteps().get(0).getParams().get("title"));
        assertEquals("项目启动会议", plan.getSteps().get(1).getParams().get("title"));
        assertEquals(List.of("S1", "S2"), plan.getSteps().get(2).getDependsOn());
    }

    @Test
    @DisplayName("查询任务生成单步查询计划")
    void queryTaskPlan() {
        AgentPlan plan = planner.plan("查看我的任务列表");

        assertEquals("QUERY_TASK", plan.getSteps().get(0).getAction());
        assertEquals("TASK", plan.getSteps().get(0).getAgent());
    }

    @Test
    @DisplayName("纯通知需求生成需确认的通知步骤")
    void notificationOnlyPlan() {
        AgentPlan plan = planner.plan("通知张三 明天上午10点开会");

        AgentStepPlan notification = plan.getSteps().get(0);
        assertEquals("S1", notification.getStepId());
        assertEquals("SEND_NOTIFICATION", notification.getAction());
        assertTrue(notification.isNeedConfirm());
        assertEquals(List.of("张三"), notification.getParams().get("receiverNames"));
    }

    @Test
    @DisplayName("给某人发送通知时接收人只取姓名，不含动词（W5.6.3 修复）")
    void notificationReceiverWithoutVerb() {
        AgentPlan plan = planner.plan("给张三发送通知 主题 项目评审会 内容 本周五下午两点开会");

        AgentStepPlan notification = plan.getSteps().get(0);
        assertEquals("SEND_NOTIFICATION", notification.getAction());
        assertEquals(List.of("张三"), notification.getParams().get("receiverNames"));
    }

    @Test
    @DisplayName("无法识别的需求返回 2001")
    void unsupportedRequestRejected() {
        BusinessException e = assertThrows(BusinessException.class, () -> planner.plan("今天天气怎么样"));
        assertEquals(2001, e.getCode());
    }

    @Test
    @DisplayName("空需求返回 2001")
    void blankRequestRejected() {
        BusinessException e = assertThrows(BusinessException.class, () -> planner.plan("  "));
        assertEquals(2001, e.getCode());
    }
}
