package com.office.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 任务执行请求（W4.4.3）。
 *
 * <p>用户身份由后端认证上下文提供，请求体只允许出现需求描述与会话 ID。</p>
 */
@Data
public class ExecuteDTO {

    @NotBlank(message = "执行需求不能为空")
    @Size(max = 2000, message = "执行需求不能超过 2000 字")
    private String userRequest;

    /** 关联会话 ID，可空 */
    private Long sessionId;
}
