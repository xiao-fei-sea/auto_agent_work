package com.office.ai.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * Agent 人工确认实体（agent_confirmation，W5.5.1）。
 */
@Data
@TableName("agent_confirmation")
public class AgentConfirmation {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long executionId;

    private Long stepId;

    private Long userId;

    /** SEND_NOTIFICATION / DELETE_FILE / CANCEL_SCHEDULE */
    private String confirmType;

    private String confirmContent;

    /** WAITING / CONFIRMED / REJECTED / TIMEOUT */
    private String confirmStatus;

    private Long handlerId;

    private LocalDateTime handleTime;

    private String remark;

    private LocalDateTime expireTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
