package com.office.ai.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 会话列表项（W3.2.2）。
 */
@Data
public class SessionVO {

    private Long id;

    private String sessionNo;

    private String title;

    private String modelName;

    private Integer messageCount;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
