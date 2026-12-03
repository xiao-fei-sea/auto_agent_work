package com.office.ai.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * Agent 工具调用记录实体（agent_tool_call，W3.3.6）。
 */
@Data
@TableName("agent_tool_call")
public class AgentToolCall {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long executionId;

    private Long stepId;

    private String agentType;

    private String toolName;

    private String requestParams;

    private String responseData;

    /** SUCCESS / FAILED / TIMEOUT */
    private String status;

    private Long duration;

    private String errorMessage;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
