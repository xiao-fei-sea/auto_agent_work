package com.office.admin.dto;

import java.time.LocalDateTime;

import org.springframework.format.annotation.DateTimeFormat;

import lombok.Data;

/**
 * 操作日志分页查询参数（GET /api/admin/log/page，W7.1.4）。
 */
@Data
public class OperationLogQueryDTO {

    private Long pageNum = 1L;

    private Long pageSize = 10L;

    /** 操作模块，模糊匹配 */
    private String module;

    /** 操作人用户名或姓名，模糊匹配 */
    private String operator;

    /** 状态：0 失败 1 成功，为空表示全部 */
    private Integer status;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;
}
