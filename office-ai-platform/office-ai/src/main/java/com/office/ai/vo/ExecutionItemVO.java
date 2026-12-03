package com.office.ai.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 执行历史列表项（W4.4.4）。
 */
@Data
public class ExecutionItemVO {

    private Long id;

    private String executionNo;

    private String userRequest;

    private String status;

    private Integer totalSteps;

    private Integer successSteps;

    private Integer failedSteps;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private LocalDateTime createTime;
}
