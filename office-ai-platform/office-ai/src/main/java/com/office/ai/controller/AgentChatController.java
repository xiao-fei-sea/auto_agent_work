package com.office.ai.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.office.ai.dto.ChatDTO;
import com.office.ai.service.AgentChatService;
import com.office.ai.vo.ChatVO;
import com.office.common.result.Result;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * AI 对话接口（W3.2.3）。
 */
@Tag(name = "AI 对话")
@RestController
@RequestMapping("/api/agent")
public class AgentChatController {

    @Resource
    private AgentChatService chatService;

    @Operation(summary = "发送对话消息", description = "会话为空时自动新建；未配置模型密钥时由离线规则引擎回复")
    @PostMapping("/chat")
    @PreAuthorize("hasPermission('agent:execute')")
    public Result<ChatVO> chat(@RequestBody @Valid ChatDTO dto) {
        return Result.success(chatService.chat(dto));
    }
}
