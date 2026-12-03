package com.office.ai.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新建会话参数（W3.2.2）。
 */
@Data
public class SessionCreateDTO {

    @Size(max = 200, message = "会话标题不能超过 200 字")
    private String title;
}
