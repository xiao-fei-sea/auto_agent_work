package com.office.workflow.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 审批记录实体（approval_record，W6.1.3）。
 *
 * <p>业务审批单与 Flowable 流程实例一一对应：processInstanceId 用于驱动流程，
 * status 为业务侧冗余状态，供列表与待办查询，避免频繁访问 Flowable 历史表。</p>
 */
@Data
@TableName("approval_record")
public class ApprovalRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String approvalNo;

    /** 流程类型：TASK / LEAVE / FILE_PUBLISH */
    private String processType;

    private String processInstanceId;

    private String title;

    private String content;

    /** 表单数据 JSON */
    private String formData;

    private Long applicantId;

    private Long currentApproverId;

    /** RUNNING / APPROVED / REJECTED / CANCELLED */
    private String status;

    private String result;

    private LocalDateTime applyTime;

    private LocalDateTime finishTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
