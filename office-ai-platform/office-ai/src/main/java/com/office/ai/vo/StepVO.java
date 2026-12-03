package com.office.ai.vo;

import java.time.LocalDateTime;
import java.util.List;

import lombok.Data;

/**
 * 执行步骤明细（W4.4.4）。
 */
@Data
public class StepVO {

    private Long id;

    private Integer stepNo;

    private String stepCode;

    private String agentType;

    private String actionType;

    private String description;

    private String status;

    private Integer retryCount;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    /** 执行耗时（毫秒），起止时间缺失时为 null */
    private Long duration;

    /** 步骤执行结果提示 */
    private String message;

    /** 步骤输出数据（工具返回的业务数据） */
    private Object data;

    /** 依赖的前置步骤编码（来自执行计划，用于展示 DAG 依赖） */
    private List<String> dependsOn;

    /** 工具调用明细 */
    private List<ToolCallVO> toolCalls;
}
