package com.office.workflow.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 审批处理参数（W6.1.3，通过 / 驳回共用）。
 */
@Data
public class ApprovalHandleDTO {

    /** 审批意见 */
    @Size(max = 500, message = "审批意见不能超过 500 字")
    private String remark;
}
