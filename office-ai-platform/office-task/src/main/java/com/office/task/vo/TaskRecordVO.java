package com.office.task.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 任务操作记录响应（GET /api/task/{id}/records，W2.2.5）。
 */
@Data
public class TaskRecordVO {

    private Long id;

    private Long operatorId;

    private String operatorName;

    private String operationType;

    private String oldValue;

    private String newValue;

    private LocalDateTime operationTime;
}
