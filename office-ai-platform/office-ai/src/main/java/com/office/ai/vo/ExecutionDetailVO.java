package com.office.ai.vo;

import java.time.LocalDateTime;
import java.util.List;

import lombok.Data;

/**
 * 执行详情（W4.4.4）。
 *
 * <p>包含执行概况、计划目标、最终结果提示与全部步骤（含工具调用明细）。</p>
 */
@Data
public class ExecutionDetailVO {

    private Long id;

    private String executionNo;

    private String userRequest;

    /** 计划目标，计划解析失败时为空 */
    private String goal;

    private String status;

    private Integer totalSteps;

    private Integer successSteps;

    private Integer failedSteps;

    /** 最终结果提示（finalResult.message） */
    private String message;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private LocalDateTime createTime;

    private List<StepVO> steps;
}
