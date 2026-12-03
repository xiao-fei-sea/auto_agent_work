package com.office.workflow.vo;

import java.time.LocalDateTime;
import java.util.Map;

import lombok.Data;

/**
 * 审批单响应（W6.1.3）。
 */
@Data
public class ApprovalVO {

    private Long id;

    private String approvalNo;

    /** TASK / LEAVE / FILE_PUBLISH */
    private String processType;

    private String processInstanceId;

    private String title;

    private String content;

    private Map<String, Object> formData;

    private Long applicantId;

    private String applicantName;

    private Long currentApproverId;

    private String currentApproverName;

    /** RUNNING / APPROVED / REJECTED / CANCELLED */
    private String status;

    private String result;

    private LocalDateTime applyTime;

    private LocalDateTime finishTime;
}
