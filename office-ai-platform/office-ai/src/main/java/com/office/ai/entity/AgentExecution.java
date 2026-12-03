package com.office.ai.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * Agent 执行主表实体（agent_execution，W3.2.1 / W4.2.1）。
 */
@Data
@TableName("agent_execution")
public class AgentExecution {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String executionNo;

    private Long sessionId;

    private Long userId;

    private String userRequest;

    /** Planner 输出的结构化计划（JSON 字符串） */
    private String executionPlan;

    /** PENDING / RUNNING / WAITING_CONFIRM / SUCCESS / FAILED / CANCELLED */
    private String status;

    private Integer totalSteps;

    private Integer successSteps;

    private Integer failedSteps;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private String finalResult;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
