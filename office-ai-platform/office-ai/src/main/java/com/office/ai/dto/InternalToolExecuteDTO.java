package com.office.ai.dto;

import java.util.LinkedHashMap;
import java.util.Map;

import com.office.ai.tool.ToolContext;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 内部工具回调请求（Python LangChain 服务 → 后端）。
 *
 * <p>身份上下文 {@link ToolContext} 由后端 {@code buildContext} 从可信登录 Token 构造、
 * 经 Python 侧原样回传，模型只能影响 {@code toolName}/{@code args}，不能伪造身份。</p>
 */
@Data
public class InternalToolExecuteDTO {

    /** Agent 类型（分组授权依据） */
    @NotBlank(message = "Agent 类型不能为空")
    private String agentType;

    /** 工具名称 */
    @NotBlank(message = "工具名称不能为空")
    private String toolName;

    /** 模型生成的工具参数（执行前由 ToolRegistry 做类型与权限校验） */
    private Map<String, Object> args = new LinkedHashMap<>();

    /** 可信身份上下文（由后端构造后回传） */
    private ToolContext context;
}
