package com.office.ai.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.office.ai.config.AiProperties;
import com.office.ai.dto.InternalToolExecuteDTO;
import com.office.ai.tool.ToolContext;
import com.office.ai.tool.ToolRegistry;
import com.office.common.result.Result;
import com.office.common.result.ResultCode;

import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * 内部工具回调端点（Python LangChain Agent 循环 → 后端执行）。
 *
 * <p>安全模型：该路径在 {@code SecurityConfig.WHITE_LIST} 白名单内（无登录上下文），
 * 仅靠 {@code X-Internal-Token} 内部共享令牌保护——令牌缺失或不匹配一律拒绝（fail-closed），
 * 比较使用常量时间算法防时序侧信道。授权、参数绑定与调用留痕仍由
 * {@link ToolRegistry} 完成，身份来自可信 Token 而非模型。</p>
 */
@Hidden
@Tag(name = "内部工具回调")
@RestController
@RequestMapping("/api/internal/agent/tools")
public class InternalToolController {

    private static final String TOKEN_HEADER = "X-Internal-Token";

    @Resource
    private AiProperties properties;

    @Resource
    private ToolRegistry toolRegistry;

    @Operation(summary = "执行工具", description = "供 Python LangChain 服务回调，需内部共享令牌")
    @PostMapping("/execute")
    public ResponseEntity<Result<?>> execute(
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestBody @Valid InternalToolExecuteDTO dto) {
        if (!tokenValid(token)) {
            // 令牌未配置（fail-closed）或不匹配
            return ResponseEntity.ok(Result.error(ResultCode.UNAUTHORIZED));
        }
        ToolContext context = dto.getContext();
        if (context == null || context.getUserId() == null) {
            return ResponseEntity.ok(Result.error(ResultCode.BAD_REQUEST, "缺少可信身份上下文"));
        }
        // 分组授权、权限点校验、参数绑定与留痕统一由 ToolRegistry 负责；
        // BusinessException 交由 GlobalExceptionHandler 转 Result.error 返回
        return ResponseEntity.ok(Result.success(
                toolRegistry.execute(dto.getAgentType(), context, dto.getToolName(), dto.getArgs())));
    }

    /** 常量时间令牌比较；未配置令牌时拒绝一切调用 */
    private boolean tokenValid(String token) {
        String expected = properties.getInternalToken();
        if (!StringUtils.hasText(expected) || token == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                token.getBytes(StandardCharsets.UTF_8));
    }
}
