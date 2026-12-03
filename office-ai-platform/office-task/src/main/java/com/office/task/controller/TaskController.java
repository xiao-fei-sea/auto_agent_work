package com.office.task.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.office.common.result.PageResult;
import com.office.common.result.Result;
import com.office.task.dto.TaskAssignDTO;
import com.office.task.dto.TaskCommentDTO;
import com.office.task.dto.TaskDTO;
import com.office.task.dto.TaskQueryDTO;
import com.office.task.dto.TaskStatusDTO;
import com.office.task.service.TaskService;
import com.office.task.vo.TaskCommentVO;
import com.office.task.vo.TaskCreatedVO;
import com.office.task.vo.TaskRecordVO;
import com.office.task.vo.TaskVO;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * 任务管理接口（W2.2）。
 */
@Tag(name = "任务管理")
@RestController
@RequestMapping("/api/task")
public class TaskController {

    @Resource
    private TaskService taskService;

    @Operation(summary = "任务分页查询", description = "多条件筛选 + 数据权限（超管全量，其余本部门/本人相关）；需 task:list")
    @GetMapping("/page")
    @PreAuthorize("hasPermission('task:list')")
    public Result<PageResult<TaskVO>> page(TaskQueryDTO query) {
        return Result.success(taskService.page(query));
    }

    @Operation(summary = "任务详情", description = "含操作记录与评论；需 task:list")
    @GetMapping("/{id}")
    @PreAuthorize("hasPermission('task:list')")
    public Result<TaskVO> detail(@PathVariable Long id) {
        return Result.success(taskService.detail(id));
    }

    @Operation(summary = "创建任务", description = "自动生成任务编号，校验截止时间；需 task:create")
    @PostMapping("/create")
    @PreAuthorize("hasPermission('task:create')")
    public Result<TaskCreatedVO> create(@RequestBody @Valid TaskDTO dto) {
        return Result.success("创建成功", taskService.create(dto));
    }

    @Operation(summary = "修改任务", description = "需 task:update")
    @PutMapping("/update")
    @PreAuthorize("hasPermission('task:update')")
    public Result<Void> update(@RequestBody @Valid TaskDTO dto) {
        taskService.update(dto);
        return Result.success("修改成功", null);
    }

    @Operation(summary = "分配任务", description = "校验负责人部门范围，写入操作记录；需 task:assign")
    @PostMapping("/assign")
    @PreAuthorize("hasPermission('task:assign')")
    public Result<Void> assign(@RequestBody @Valid TaskAssignDTO dto) {
        taskService.assign(dto);
        return Result.success("分配成功", null);
    }

    @Operation(summary = "更新任务状态与进度", description = "按 0→1→2 流转，未完成可取消；需 task:update")
    @PutMapping("/{id}/status")
    @PreAuthorize("hasPermission('task:update')")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestBody @Valid TaskStatusDTO dto) {
        taskService.updateStatus(id, dto);
        return Result.success("状态已更新", null);
    }

    @Operation(summary = "删除任务", description = "逻辑删除；需 task:delete")
    @DeleteMapping("/delete")
    @PreAuthorize("hasPermission('task:delete')")
    public Result<Void> delete(@RequestParam Long id) {
        taskService.delete(id);
        return Result.success("删除成功", null);
    }

    @Operation(summary = "添加任务评论", description = "需 task:comment")
    @PostMapping("/{id}/comment")
    @PreAuthorize("hasPermission('task:comment')")
    public Result<Void> comment(@PathVariable Long id, @RequestBody @Valid TaskCommentDTO dto) {
        taskService.comment(id, dto);
        return Result.success("评论成功", null);
    }

    @Operation(summary = "任务操作记录", description = "需 task:list")
    @GetMapping("/{id}/records")
    @PreAuthorize("hasPermission('task:list')")
    public Result<List<TaskRecordVO>> records(@PathVariable Long id) {
        return Result.success(taskService.records(id));
    }

    @Operation(summary = "任务评论列表", description = "需 task:list")
    @GetMapping("/{id}/comments")
    @PreAuthorize("hasPermission('task:list')")
    public Result<List<TaskCommentVO>> comments(@PathVariable Long id) {
        return Result.success(taskService.comments(id));
    }
}
