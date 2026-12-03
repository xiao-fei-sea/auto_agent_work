package com.office.ai.tool;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.ai.support.DateTextParser;
import com.office.common.result.PageResult;
import com.office.task.dto.TaskAssignDTO;
import com.office.task.dto.TaskDTO;
import com.office.task.dto.TaskQueryDTO;
import com.office.task.service.TaskService;
import com.office.task.vo.TaskCreatedVO;
import com.office.task.vo.TaskVO;
import com.office.system.entity.SysUser;

import jakarta.annotation.Resource;

/**
 * 任务工具集（W3.3.3）。
 *
 * <p>工具只负责参数归一与调用真实 {@link TaskService}；身份从 {@link ToolContext}
 * 获取，权限由工具注册表与 Service 层双重校验，模型无法越权指定负责人范围。</p>
 */
@Component
public class TaskTools implements ToolProvider {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Resource
    private TaskService taskService;

    @Resource
    private EmployeeResolver employeeResolver;

    @OfficeTool(name = "createTask", group = "TASK", permission = "task:create",
            description = "创建办公任务。需要任务标题；可选负责人姓名、截止时间（支持“本周五”“明天”“2026-12-05 18:00”）、描述与优先级（0低 1中 2高）")
    public Map<String, Object> createTask(
            @ToolParam(value = "title", description = "任务标题", required = true) String title,
            @ToolParam(value = "assigneeName", description = "负责人姓名，缺省为当前用户") String assigneeName,
            @ToolParam(value = "deadline", description = "截止时间，如 2026-12-05 18:00 或 本周五") String deadline,
            @ToolParam(value = "description", description = "任务描述") String description,
            @ToolParam(value = "priority", description = "优先级：0 低 1 中 2 高") Integer priority,
            ToolContext context) {

        SysUser assignee = employeeResolver.resolve(context.getUserId(), assigneeName);
        LocalDateTime deadlineTime = DateTextParser.parseDeadline(deadline);

        TaskDTO dto = new TaskDTO();
        dto.setTitle(title.trim());
        dto.setDescription(description);
        dto.setAssigneeId(assignee.getId());
        dto.setPriority(priority == null ? 2 : priority);
        dto.setDeadline(deadlineTime);
        dto.setStartTime(LocalDateTime.now());

        TaskCreatedVO created = taskService.createByAgent(dto,
                context.getExecutionId() == null || context.getExecutionId() == 0L ? null : context.getExecutionId());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("taskId", created.getTaskId());
        result.put("taskNo", created.getTaskNo());
        result.put("title", title.trim());
        result.put("assigneeName", assignee.getRealName());
        result.put("deadline", deadlineTime.format(FORMATTER));
        result.put("message", "任务「" + title.trim() + "」已创建，负责人 " + assignee.getRealName()
                + "，截止时间 " + deadlineTime.format(FORMATTER));
        return result;
    }

    @OfficeTool(name = "updateTask", group = "TASK", permission = "task:update",
            description = "修改任务：可更新标题、优先级、截止时间、完成进度（0-100）")
    public Map<String, Object> updateTask(
            @ToolParam(value = "taskId", description = "任务 ID", required = true) Long taskId,
            @ToolParam(value = "title", description = "新标题") String title,
            @ToolParam(value = "priority", description = "新优先级 0/1/2") Integer priority,
            @ToolParam(value = "deadline", description = "新截止时间") String deadline,
            @ToolParam(value = "progress", description = "完成进度 0-100") Integer progress) {

        TaskVO existing = taskService.detail(taskId);

        TaskDTO dto = new TaskDTO();
        dto.setId(taskId);
        dto.setTitle(StringUtils.hasText(title) ? title.trim() : existing.getTitle());
        dto.setDescription(existing.getDescription());
        dto.setAssigneeId(existing.getAssigneeId());
        dto.setPriority(priority == null ? existing.getPriority() : priority);
        dto.setProgress(progress == null ? existing.getProgress() : progress);
        dto.setStartTime(existing.getStartTime());
        dto.setDeadline(StringUtils.hasText(deadline)
                ? DateTextParser.parseDeadline(deadline) : existing.getDeadline());
        taskService.update(dto);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("taskId", taskId);
        result.put("title", dto.getTitle());
        result.put("message", "任务「" + dto.getTitle() + "」已更新");
        return result;
    }

    @OfficeTool(name = "queryTask", group = "TASK", permission = "task:list",
            description = "查询当前用户可见的任务列表，支持标题关键字与状态筛选（0 待开始 1 进行中 2 已完成 3 已取消）")
    public Map<String, Object> queryTask(
            @ToolParam(value = "keyword", description = "任务标题关键字") String keyword,
            @ToolParam(value = "status", description = "任务状态") Integer status) {

        TaskQueryDTO query = new TaskQueryDTO();
        query.setPageNum(1L);
        query.setPageSize(10L);
        query.setTitle(keyword);
        query.setStatus(status);
        PageResult<TaskVO> page = taskService.page(query);

        List<Map<String, Object>> items = page.getList().stream().map(task -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", task.getId());
            item.put("taskNo", task.getTaskNo());
            item.put("title", task.getTitle());
            item.put("assigneeName", task.getAssigneeName());
            item.put("status", task.getStatus());
            item.put("progress", task.getProgress());
            item.put("deadline", task.getDeadline() == null ? null : task.getDeadline().format(FORMATTER));
            return item;
        }).toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("total", page.getTotal());
        result.put("tasks", items);
        result.put("message", items.isEmpty() ? "没有查询到符合条件的任务" : "共查询到 " + page.getTotal() + " 条任务");
        return result;
    }

    @OfficeTool(name = "assignTask", group = "TASK", permission = "task:assign",
            description = "把任务分配给指定员工，需要任务 ID 与员工姓名")
    public Map<String, Object> assignTask(
            @ToolParam(value = "taskId", description = "任务 ID", required = true) Long taskId,
            @ToolParam(value = "assigneeName", description = "新负责人姓名", required = true) String assigneeName,
            ToolContext context) {

        SysUser assignee = employeeResolver.resolve(null, assigneeName);
        TaskAssignDTO dto = new TaskAssignDTO();
        dto.setTaskId(taskId);
        dto.setAssigneeId(assignee.getId());
        taskService.assign(dto);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("taskId", taskId);
        result.put("assigneeName", assignee.getRealName());
        result.put("message", "任务已分配给 " + assignee.getRealName());
        return result;
    }

}
