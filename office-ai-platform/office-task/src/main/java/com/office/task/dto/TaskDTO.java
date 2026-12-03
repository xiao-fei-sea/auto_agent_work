package com.office.task.dto;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.Data;

/**
 * 任务新增/修改请求参数（POST /api/task/create、PUT /api/task/update，W2.2.2）。
 */
@Data
public class TaskDTO {

    /** 修改时必填 */
    private Long id;

    @NotBlank(message = "任务标题不能为空")
    @Size(max = 200, message = "任务标题最长 200 字")
    private String title;

    private String description;

    /** 新增必填；修改时可空表示不变更负责人 */
    private Long assigneeId;

    /** 优先级：0 低 1 中 2 高 */
    private Integer priority;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    @NotNull(message = "截止时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime deadline;

    /** 完成进度 0-100 */
    private Integer progress;
}
