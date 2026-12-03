package com.office.ai.dto;

import lombok.Data;

/**
 * 执行历史分页查询参数（W4.4.4）。
 */
@Data
public class ExecutionQueryDTO {

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    /** 执行状态筛选：PENDING / RUNNING / WAITING_CONFIRM / SUCCESS / FAILED / CANCELLED */
    private String status;

    /** 关键字，匹配执行编号或用户需求 */
    private String keyword;
}
