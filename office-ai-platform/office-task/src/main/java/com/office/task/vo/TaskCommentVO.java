package com.office.task.vo;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 任务评论响应（W2.2.5）。
 */
@Data
public class TaskCommentVO {

    private Long id;

    private Long userId;

    private String userName;

    private String content;

    private LocalDateTime createTime;
}
