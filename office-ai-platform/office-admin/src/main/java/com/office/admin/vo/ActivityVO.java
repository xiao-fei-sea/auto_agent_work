package com.office.admin.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 最近动态项（工作台，W2.5.1）。
 */
@Data
public class ActivityVO {

    private Long id;

    private String operatorName;

    /** CREATE/UPDATE/ASSIGN/STATUS/COMMENT/DELETE */
    private String operationType;

    private String content;

    private LocalDateTime operationTime;
}
