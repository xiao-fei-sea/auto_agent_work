package com.office.ai.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 人工确认请求（W5.5.4）。
 *
 * <p>确认人身份取自后端认证上下文，请求体只允许出现确认结论与备注。</p>
 */
@Data
public class ConfirmDTO {

    /** true 确认继续执行，false 拒绝并取消执行 */
    @NotNull(message = "确认结论不能为空")
    private Boolean confirmed;

    @Size(max = 500, message = "备注不能超过 500 字")
    private String remark;
}
