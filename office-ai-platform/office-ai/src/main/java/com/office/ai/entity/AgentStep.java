package com.office.ai.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * Agent 步骤执行实体（agent_step，W3.2.1 / W4.2.1）。
 */
@Data
@TableName("agent_step")
public class AgentStep {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long executionId;

    private Integer stepNo;

    private String stepCode;

    /** TASK / CALENDAR / FILE / NOTIFICATION / REVIEWER */
    private String agentType;

    private String actionType;

    private String description;

    /** 依赖步骤编码 JSON，如 ["S1","S2"] */
    private String dependsOn;

    private String inputData;

    private String outputData;

    private String status;

    private Integer retryCount;

    private String idempotentKey;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
