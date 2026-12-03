package com.office.ai.agent.impl;

import java.time.LocalDateTime;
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
import com.office.ai.llm.LlmChatRequest;
import com.office.ai.llm.LlmChatResponse;
import com.office.ai.llm.LlmClient;
import com.office.ai.llm.LlmMessage;
import com.office.ai.support.DateTextParser;
import com.office.ai.support.JsonUtils;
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

    @Resource
    private LlmClient llmClient;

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

        boolean programmaticPass = checks.stream().allMatch(check -> Boolean.TRUE.equals(check.get("pass")));
        Map<String, Object> semantic = semanticCheck(context);
        boolean semanticSkipped = Boolean.TRUE.equals(semantic.get("skipped"));
        boolean semanticPass = semanticSkipped || Boolean.TRUE.equals(semantic.get("pass"));
        boolean pass = programmaticPass && semanticPass;

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("pass", pass);
        payload.put("checks", checks);
        payload.put("checkedCount", checks.size());
        payload.put("semanticSkipped", semanticSkipped);
        payload.put("semantic", semantic);

        if (!programmaticPass) {
            String reason = checks.stream()
                    .filter(check -> !Boolean.TRUE.equals(check.get("pass")))
                    .map(check -> String.valueOf(check.get("message")))
                    .reduce((first, second) -> first + "；" + second)
                    .orElse("存在未通过的校验项");
            return fail("执行结果复核未通过：" + reason, payload);
        }
        if (!semanticPass) {
            return fail("执行结果语义复核未通过：" + semantic.get("reason"), payload);
        }
        if (checks.isEmpty()) {
            return AgentResult.success("没有需要回查的业务数据，复核通过", payload);
        }
        String message = semanticSkipped
                ? "复核通过，共校验 " + checks.size() + " 项业务数据（语义校验已跳过）"
                : "复核通过，共校验 " + checks.size() + " 项业务数据，语义校验一致";
        return AgentResult.success(message, payload);
    }

    private AgentResult fail(String message, Map<String, Object> payload) {
        AgentResult result = AgentResult.fail(ResultCode.SERVER_ERROR.getCode(), message);
        result.setData(payload);
        return result;
    }

    /**
     * AI 语义校验（W4.3.5）：模型可用时比对「用户原始需求 vs 各步骤执行结果」，
     * 不可用或校验异常时跳过并标注 semanticSkipped=true，不影响程序化校验结论。
     */
    private Map<String, Object> semanticCheck(AgentContext context) {
        Map<String, Object> semantic = new LinkedHashMap<>();
        if (!llmClient.isAvailable()) {
            semantic.put("skipped", true);
            semantic.put("reason", "未配置模型密钥，语义校验跳过");
            return semantic;
        }
        try {
            LlmChatRequest request = new LlmChatRequest();
            request.setJsonMode(true);
            request.setTemperature(0.0);
            request.getMessages().add(LlmMessage.system(
                    "你是办公自动化执行结果校验助手。对比用户原始需求与各步骤执行结果，判断是否完整满足需求。"
                            + "只输出 JSON：{\"pass\":true 或 false,\"reason\":\"中文原因，50 字以内\"}，不要输出其他内容。"));
            request.getMessages().add(LlmMessage.user("用户原始需求："
                    + (context.getUserRequest() == null ? "" : context.getUserRequest())
                    + "\n各步骤执行结果：" + JsonUtils.toJson(context.getVariables())));
            LlmChatResponse response = llmClient.chat(request);
            Map<String, Object> parsed = JsonUtils.toMap(response == null ? null : response.getContent());
            if (parsed.isEmpty() || parsed.get("pass") == null) {
                semantic.put("skipped", true);
                semantic.put("reason", "模型语义校验输出非法，已跳过");
                return semantic;
            }
            semantic.put("skipped", false);
            semantic.put("pass", Boolean.parseBoolean(String.valueOf(parsed.get("pass"))));
            semantic.put("reason", parsed.get("reason") == null ? "模型未给出原因" : String.valueOf(parsed.get("reason")));
            return semantic;
        } catch (Exception e) {
            semantic.put("skipped", true);
            semantic.put("reason", "语义校验调用失败，已跳过：" + e.getMessage());
            return semantic;
        }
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
                        && !sameMinute(schedule.getStartTime(), expectedStart)) {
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

    /** 时间一致性：容忍「yyyy-MM-dd HH:mm」与「yyyy-MM-dd HH:mm:ss」等格式差异，按分钟比较 */
    private boolean sameMinute(LocalDateTime actual, String expected) {
        LocalDateTime parsed = DateTextParser.parseDateTime(expected, actual.toLocalTime());
        if (parsed == null) {
            return true;
        }
        return actual.withSecond(0).withNano(0).equals(parsed.withSecond(0).withNano(0));
    }

    private Long toLong(Object value) {        if (value == null) {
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
