package com.office.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 会话改名参数（W3.2.2）。
 */
@Data
public class SessionRenameDTO {

    @NotBlank(message = "会话标题不能为空")
    @Size(max = 200, message = "会话标题不能超过 200 字")
    private String title;
}
