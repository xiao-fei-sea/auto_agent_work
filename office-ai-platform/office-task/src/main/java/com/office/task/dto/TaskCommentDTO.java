package com.office.task.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.Data;

/**
 * 任务评论请求参数（POST /api/task/{id}/comment，W2.2.5）。
 */
@Data
public class TaskCommentDTO {

    @NotBlank(message = "评论内容不能为空")
    @Size(max = 500, message = "评论内容最长 500 字")
    private String content;
}
