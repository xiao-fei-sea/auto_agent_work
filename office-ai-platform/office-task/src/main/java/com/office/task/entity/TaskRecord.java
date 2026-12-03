package com.office.task.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 任务操作记录实体（task_record，W2.2.5）。
 */
@Data
@TableName("task_record")
public class TaskRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long taskId;

    private Long operatorId;

    /** 操作类型：CREATE/UPDATE/ASSIGN/STATUS/COMMENT/DELETE */
    private String operationType;

    private String oldValue;

    private String newValue;

    private LocalDateTime operationTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
