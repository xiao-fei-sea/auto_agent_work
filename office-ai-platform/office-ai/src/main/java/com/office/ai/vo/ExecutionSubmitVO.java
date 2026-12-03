package com.office.ai.vo;

import lombok.Data;

/**
 * 执行提交响应（W4.4.3）。
 *
 * <p>同步执行完成后返回执行编号与最终状态，供前端跳转执行详情。</p>
 */
@Data
public class ExecutionSubmitVO {

    private Long executionId;

    private String executionNo;

    /** PENDING / RUNNING / WAITING_CONFIRM / SUCCESS / FAILED / CANCELLED */
    private String status;

    private Integer totalSteps;

    private Integer successSteps;

    private Integer failedSteps;
}
