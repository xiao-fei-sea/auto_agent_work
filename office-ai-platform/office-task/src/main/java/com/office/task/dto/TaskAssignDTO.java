package com.office.task.dto;

import jakarta.validation.constraints.NotNull;

import lombok.Data;

/**
 * 任务分配请求参数（POST /api/task/assign，W2.2.3）。
 */
@Data
public class TaskAssignDTO {

    @NotNull(message = "任务 ID 不能为空")
    private Long taskId;

    @NotNull(message = "负责人不能为空")
    private Long assigneeId;
}
