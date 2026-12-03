package com.office.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * AI 对话请求（W3.2.3）。
 *
 * <p>用户身份由后端认证上下文提供，请求体只允许出现消息内容与会话 ID。</p>
 */
@Data
public class ChatDTO {

    @NotBlank(message = "消息内容不能为空")
    @Size(max = 2000, message = "单条消息不能超过 2000 字")
    private String message;

    /** 会话 ID，为空时自动新建会话 */
    private Long sessionId;
}
