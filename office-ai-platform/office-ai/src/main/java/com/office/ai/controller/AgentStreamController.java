package com.office.ai.controller;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.office.ai.entity.AgentExecution;
import com.office.ai.mapper.AgentExecutionMapper;
import com.office.ai.sse.AgentEventPublisher;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;

/**
 * 执行过程 SSE 推送接口（W6.2.1）。
 *
 * <p>浏览器 EventSource 无法设置请求头，因此该路径支持 {@code ?token=} 认证
 * （仅限 {@code /api/agent/stream/**}，其余路径仍只认 Authorization 头）；
 * 连接建立时校验发起人或超级管理员可见性。</p>
 */
@Tag(name = "Agent 流式推送")
@RestController
@RequestMapping("/api/agent")
public class AgentStreamController {

    @Resource
    private AgentEventPublisher eventPublisher;

    @Resource
    private AgentExecutionMapper executionMapper;

    @Operation(summary = "订阅执行过程事件", description = "text/event-stream，支持 Last-Event-ID 断线续传")
    @GetMapping(value = "/stream/{executionId}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasPermission('agent:execute')")
    public SseEmitter stream(@PathVariable Long executionId,
                             @RequestParam(value = "lastEventId", required = false) Long lastEventId,
                             @RequestHeader(value = "Last-Event-ID", required = false) Long headerLastEventId) {
        AgentExecution execution = executionMapper.selectById(executionId);
        if (execution == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "执行记录不存在：" + executionId);
        }
        LoginUser loginUser = SecurityUtils.requireLogin();
        boolean superAdmin = loginUser.getRoles() != null && loginUser.getRoles().contains("SUPER_ADMIN");
        if (!superAdmin && !loginUser.getId().equals(execution.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权查看该执行事件流");
        }
        Long fromEventId = lastEventId != null ? lastEventId : headerLastEventId;
        return eventPublisher.subscribe(executionId, fromEventId);
    }
}
