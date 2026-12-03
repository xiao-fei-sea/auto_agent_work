package com.office.task.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 任务信息实体（task_info，W2.2.1）。
 */
@Data
@TableName("task_info")
public class TaskInfo {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String taskNo;

    private String title;

    private String description;

    private Long creatorId;

    private Long assigneeId;

    private Long deptId;

    /** 优先级：0 低 1 中 2 高 */
    private Integer priority;

    /** 状态：0 待开始 1 进行中 2 已完成 3 已取消 */
    private Integer status;

    /** 完成进度 0-100 */
    private Integer progress;

    private LocalDateTime startTime;

    private LocalDateTime deadline;

    /** 来源：0 人工创建 1 AI 创建 */
    private Integer sourceType;

    private Long agentExecutionId;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
