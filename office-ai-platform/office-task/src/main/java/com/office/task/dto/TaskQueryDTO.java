package com.office.task.dto;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import lombok.Data;

/**
 * 任务分页查询参数（GET /api/task/page，W2.2.1）。
 */
@Data
public class TaskQueryDTO {

    private Long pageNum = 1L;

    private Long pageSize = 10L;

    /** 标题模糊查询 */
    private String title;

    private Integer status;

    private Integer priority;

    private Long assigneeId;

    private Long deptId;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;
}
