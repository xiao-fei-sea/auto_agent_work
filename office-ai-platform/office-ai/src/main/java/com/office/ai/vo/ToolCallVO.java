package com.office.ai.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 工具调用明细（W4.4.4）。
 */
@Data
public class ToolCallVO {

    private Long id;

    private String toolName;

    /** SUCCESS / FAILED / TIMEOUT */
    private String status;

    private Long duration;

    private String requestParams;

    private String responseData;

    private String errorMessage;

    private LocalDateTime createTime;
}
