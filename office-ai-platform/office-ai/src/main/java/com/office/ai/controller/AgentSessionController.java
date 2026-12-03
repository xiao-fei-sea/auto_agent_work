package com.office.ai.controller;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.office.ai.dto.SessionCreateDTO;
import com.office.ai.dto.SessionQueryDTO;
import com.office.ai.dto.SessionRenameDTO;
import com.office.ai.service.AgentSessionService;
import com.office.ai.vo.MessageVO;
import com.office.ai.vo.SessionVO;
import com.office.common.result.PageResult;
import com.office.common.result.Result;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * Agent 会话管理接口（W3.2.2）。
 */
@Tag(name = "AI 会话管理")
@RestController
@RequestMapping("/api/agent/session")
public class AgentSessionController {

    @Resource
    private AgentSessionService sessionService;

    @Operation(summary = "历史会话分页", description = "仅返回当前登录用户的会话，按最近使用排序")
    @GetMapping("/page")
    public Result<PageResult<SessionVO>> page(SessionQueryDTO query) {
        return Result.success(sessionService.page(query));
    }

    @Operation(summary = "新建会话")
    @PostMapping("/create")
    public Result<SessionVO> create(@RequestBody(required = false) @Valid SessionCreateDTO dto) {
        return Result.success("创建成功", sessionService.create(dto == null ? null : dto.getTitle()));
    }

    @Operation(summary = "修改会话标题")
    @PutMapping("/{id}/rename")
    public Result<Void> rename(@PathVariable Long id, @RequestBody @Valid SessionRenameDTO dto) {
        sessionService.rename(id, dto.getTitle());
        return Result.success("修改成功", null);
    }

    @Operation(summary = "删除会话", description = "逻辑删除，仅本人可操作")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        sessionService.delete(id);
        return Result.success("删除成功", null);
    }

    @Operation(summary = "会话消息列表", description = "按时间升序返回历史消息")
    @GetMapping("/{id}/messages")
    public Result<List<MessageVO>> messages(@PathVariable Long id) {
        return Result.success(sessionService.messages(id));
    }
}
