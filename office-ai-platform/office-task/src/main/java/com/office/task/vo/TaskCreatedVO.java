package com.office.task.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 任务创建响应（POST /api/task/create）。
 */
@Data
@AllArgsConstructor
public class TaskCreatedVO {

    private Long taskId;

    private String taskNo;
}
