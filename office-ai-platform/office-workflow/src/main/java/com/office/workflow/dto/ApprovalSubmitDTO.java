package com.office.workflow.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 审批申请提交参数（W6.1.3，POST /api/approval/submit）。
 */
@Data
public class ApprovalSubmitDTO {

    /** 流程类型：TASK / LEAVE / FILE_PUBLISH */
    @NotBlank(message = "流程类型不能为空")
    @Pattern(regexp = "TASK|LEAVE|FILE_PUBLISH", message = "流程类型只能是 TASK / LEAVE / FILE_PUBLISH")
    private String processType;

    @NotBlank(message = "申请标题不能为空")
    @Size(max = 200, message = "申请标题不能超过 200 字")
    private String title;

    @Size(max = 2000, message = "申请内容不能超过 2000 字")
    private String content;

    /** 流程表单数据，原样写入 approval_record.form_data */
    private Map<String, Object> formData;
}
