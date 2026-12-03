package com.office.ai.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 会话消息（W3.2.2）。
 */
@Data
public class MessageVO {

    private Long id;

    /** USER / ASSISTANT / SYSTEM */
    private String role;

    private String content;

    private Integer tokenCount;

    private LocalDateTime createTime;
}
