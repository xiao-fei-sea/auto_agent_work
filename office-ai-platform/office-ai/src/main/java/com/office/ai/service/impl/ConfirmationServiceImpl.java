package com.office.ai.service.impl;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.office.ai.entity.AgentConfirmation;
import com.office.ai.entity.AgentExecution;
import com.office.ai.entity.AgentStep;
import com.office.ai.mapper.AgentConfirmationMapper;
import com.office.ai.service.ConfirmationService;

import jakarta.annotation.Resource;

/**
 * 人工确认服务实现（W5.5.1）。
 *
 * <p>同一执行同一时刻只保留一条 WAITING 记录；处理时用状态条件更新，
 * 并发重复处理只有一次成功。确认记录不设置自动执行逻辑，超时后仍保持 WAITING，
 * 由发起人显式确认或取消。</p>
 */
@Service
public class ConfirmationServiceImpl implements ConfirmationService {

    /** 状态：待确认 */
    public static final String STATUS_WAITING = "WAITING";

    /** 状态：已确认 */
    public static final String STATUS_CONFIRMED = "CONFIRMED";

    /** 状态：已拒绝 */
    public static final String STATUS_REJECTED = "REJECTED";

    /** 超时提示时间：2 小时后标记过期时间（仅提示，不自动执行） */
    private static final long EXPIRE_HOURS = 2L;

    @Resource
    private AgentConfirmationMapper confirmationMapper;

    @Override
    public AgentConfirmation createWaiting(AgentExecution execution, AgentStep step,
                                           String confirmType, String content) {
        AgentConfirmation existing = findWaiting(execution.getId());
        if (existing != null) {
            return existing;
        }
        AgentConfirmation confirmation = new AgentConfirmation();
        confirmation.setExecutionId(execution.getId());
        confirmation.setStepId(step.getId());
        confirmation.setUserId(execution.getUserId());
        confirmation.setConfirmType(confirmType);
        confirmation.setConfirmContent(content);
        confirmation.setConfirmStatus(STATUS_WAITING);
        confirmation.setExpireTime(LocalDateTime.now().plusHours(EXPIRE_HOURS));
        confirmationMapper.insert(confirmation);
        return confirmation;
    }

    @Override
    public AgentConfirmation findWaiting(Long executionId) {
        return confirmationMapper.selectOne(new LambdaQueryWrapper<AgentConfirmation>()
                .eq(AgentConfirmation::getExecutionId, executionId)
                .eq(AgentConfirmation::getConfirmStatus, STATUS_WAITING)
                .orderByDesc(AgentConfirmation::getId)
                .last("LIMIT 1"));
    }

    @Override
    public List<AgentConfirmation> listByExecution(Long executionId) {
        return confirmationMapper.selectList(new LambdaQueryWrapper<AgentConfirmation>()
                .eq(AgentConfirmation::getExecutionId, executionId)
                .orderByAsc(AgentConfirmation::getId));
    }

    @Override
    public AgentConfirmation findWaitingByStep(Long stepId) {
        if (stepId == null) {
            return null;
        }
        return confirmationMapper.selectOne(new LambdaQueryWrapper<AgentConfirmation>()
                .eq(AgentConfirmation::getStepId, stepId)
                .eq(AgentConfirmation::getConfirmStatus, STATUS_WAITING)
                .orderByDesc(AgentConfirmation::getId)
                .last("LIMIT 1"));
    }

    @Override
    public boolean handle(Long id, String status, Long handlerId, String remark) {
        if (id == null || !StringUtils.hasText(status)) {
            return false;
        }
        int rows = confirmationMapper.update(null, new LambdaUpdateWrapper<AgentConfirmation>()
                .eq(AgentConfirmation::getId, id)
                .eq(AgentConfirmation::getConfirmStatus, STATUS_WAITING)
                .set(AgentConfirmation::getConfirmStatus, status)
                .set(AgentConfirmation::getHandlerId, handlerId)
                .set(AgentConfirmation::getHandleTime, LocalDateTime.now())
                .set(AgentConfirmation::getRemark, remark));
        return rows > 0;
    }
}
