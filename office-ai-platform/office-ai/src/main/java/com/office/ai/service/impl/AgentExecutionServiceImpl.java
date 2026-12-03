package com.office.ai.service.impl;

import org.springframework.stereotype.Service;

import com.office.ai.coordinator.Coordinator;
import com.office.ai.dto.ExecuteDTO;
import com.office.ai.service.AgentExecutionService;
import com.office.ai.service.AgentSessionService;
import com.office.ai.vo.ExecutionSubmitVO;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;

import jakarta.annotation.Resource;

/**
 * Agent 执行服务实现（W4.4.3）。
 *
 * <p>身份一律取自认证上下文；携带会话 ID 时校验会话归属，避免跨用户提交。</p>
 */
@Service
public class AgentExecutionServiceImpl implements AgentExecutionService {

    @Resource
    private Coordinator coordinator;

    @Resource
    private AgentSessionService sessionService;

    @Override
    public ExecutionSubmitVO submit(ExecuteDTO dto) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        Long sessionId = dto.getSessionId();
        if (sessionId != null) {
            sessionService.requireOwned(sessionId);
        }
        return coordinator.submit(loginUser, dto.getUserRequest().trim(), sessionId);
    }
}
