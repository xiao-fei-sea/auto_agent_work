package com.office.ai.agent.impl;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.ai.agent.AgentContext;
import com.office.ai.agent.AgentResult;
import com.office.ai.agent.AgentType;
import com.office.ai.agent.OfficeAgent;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.schedule.service.ScheduleService;
import com.office.schedule.vo.ScheduleVO;
import com.office.task.service.TaskService;
import com.office.task.vo.TaskVO;

import jakarta.annotation.Resource;

/**
 * 复核 Agent（W4.3.4）。
 *
 * <p>读取前序步骤输出（{@link AgentContext#getVariables()}），按业务主键回查数据库，
 * 核对数据是否真实落库、标题与负责人等关键字段是否一致，输出 checks 列表与整体 pass。
 * 复核不通过将使该步骤失败，由调度层决定后续处理。</p>
 */
@Component
public class ReviewerAgent implements OfficeAgent {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Resource
    private TaskService taskService;

    @Resource
    private ScheduleService scheduleService;

    @Override
    public String getAgentType() {
        return AgentType.REVIEWER.name();
    }

    @Override
    public AgentResult execute(AgentContext context) {
        List<Map<String, Object>> checks = new ArrayList<>();
        Map<String, Object> variables = context.getVariables() == null ? Map.of() : context.getVariables();
        for (Map.Entry<String, Object> entry : variables.entrySet()) {
            if (!(entry.getValue() instanceof Map<?, ?> raw)) {
                continue;
            }
            Map<String, Object> data = new LinkedHashMap<>();
            raw.forEach((key, value) -> data.put(String.valueOf(key), value));
            if (data.get("taskId") != null) {
                checks.add(checkTask(entry.getKey(), data));
            } else if (data.get("scheduleId") != null) {
                checks.add(checkSchedule(entry.getKey(), data));
            }
        }

        boolean pass = checks.stream().allMatch(check -> Boolean.TRUE.equals(check.get("pass")));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("pass", pass);
        payload.put("checks", checks);
        payload.put("checkedCount", checks.size());

        if (checks.isEmpty()) {
            return AgentResult.success("没有需要回查的业务数据，复核通过", payload);
        }
        if (!pass) {
            String reason = checks.stream()
                    .filter(check -> !Boolean.TRUE.equals(check.get("pass")))
                    .map(check -> String.valueOf(check.get("message")))
                    .reduce((first, second) -> first + "；" + second)
                    .orElse("存在未通过的校验项");
            AgentResult result = AgentResult.fail(ResultCode.SERVER_ERROR.getCode(), "执行结果复核未通过：" + reason);
            result.setData(payload);
            return result;
        }
        return AgentResult.success("复核通过，共校验 " + checks.size() + " 项业务数据", payload);
    }

    // ---------------- 任务回查 ----------------

    private Map<String, Object> checkTask(String stepCode, Map<String, Object> data) {
        Map<String, Object> check = new LinkedHashMap<>();
        check.put("step", stepCode);
        check.put("type", "TASK");
        Long taskId = toLong(data.get("taskId"));
        check.put("target", taskId);

        List<String> issues = new ArrayList<>();
        try {
            TaskVO task = taskId == null ? null : taskService.detail(taskId);
            if (task == null) {
                issues.add("任务 " + taskId + " 不存在");
            } else {
                String expectedTitle = text(data.get("title"));
                if (StringUtils.hasText(expectedTitle) && !expectedTitle.equals(task.getTitle())) {
                    issues.add("任务标题不一致（期望 " + expectedTitle + "，实际 " + task.getTitle() + "）");
                }
                String expectedAssignee = text(data.get("assigneeName"));
                if (StringUtils.hasText(expectedAssignee) && StringUtils.hasText(task.getAssigneeName())
                        && !expectedAssignee.equals(task.getAssigneeName())) {
                    issues.add("任务负责人不一致（期望 " + expectedAssignee + "，实际 " + task.getAssigneeName() + "）");
                }
            }
        } catch (BusinessException e) {
            issues.add("任务回查失败：" + e.getMessage());
        } catch (Exception e) {
            issues.add("任务回查异常：" + e.getMessage());
        }

        check.put("pass", issues.isEmpty());
        check.put("message", issues.isEmpty() ? "任务 " + taskId + " 落库正确" : String.join("；", issues));
        return check;
    }

    // ---------------- 日程回查 ----------------

    private Map<String, Object> checkSchedule(String stepCode, Map<String, Object> data) {
        Map<String, Object> check = new LinkedHashMap<>();
        check.put("step", stepCode);
        check.put("type", "CALENDAR");
        Long scheduleId = toLong(data.get("scheduleId"));
        check.put("target", scheduleId);

        List<String> issues = new ArrayList<>();
        try {
            ScheduleVO schedule = scheduleId == null ? null : scheduleService.detail(scheduleId);
            if (schedule == null) {
                issues.add("日程 " + scheduleId + " 不存在");
            } else {
                String expectedTitle = text(data.get("title"));
                if (StringUtils.hasText(expectedTitle) && !expectedTitle.equals(schedule.getTitle())) {
                    issues.add("日程标题不一致（期望 " + expectedTitle + "，实际 " + schedule.getTitle() + "）");
                }
                String expectedStart = text(data.get("startTime"));
                if (StringUtils.hasText(expectedStart) && schedule.getStartTime() != null
                        && !expectedStart.equals(schedule.getStartTime().format(FORMATTER))) {
                    issues.add("日程开始时间不一致（期望 " + expectedStart
                            + "，实际 " + schedule.getStartTime().format(FORMATTER) + "）");
                }
            }
        } catch (BusinessException e) {
            issues.add("日程回查失败：" + e.getMessage());
        } catch (Exception e) {
            issues.add("日程回查异常：" + e.getMessage());
        }

        check.put("pass", issues.isEmpty());
        check.put("message", issues.isEmpty() ? "日程 " + scheduleId + " 落库正确" : String.join("；", issues));
        return check;
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String text(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }
}
