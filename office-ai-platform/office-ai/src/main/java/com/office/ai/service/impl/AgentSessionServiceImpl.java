package com.office.ai.service.impl;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.office.ai.dto.SessionQueryDTO;
import com.office.ai.entity.AgentMessage;
import com.office.ai.entity.AgentSession;
import com.office.ai.llm.LlmClient;
import com.office.ai.mapper.AgentMessageMapper;
import com.office.ai.mapper.AgentSessionMapper;
import com.office.ai.service.AgentSessionService;
import com.office.ai.support.SessionMemoryStore;
import com.office.ai.vo.MessageVO;
import com.office.ai.vo.SessionVO;
import com.office.common.exception.BusinessException;
import com.office.common.result.PageResult;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;

import jakarta.annotation.Resource;

/**
 * Agent 会话服务实现（W3.2.2）。
 */
@Service
public class AgentSessionServiceImpl implements AgentSessionService {

    private static final DateTimeFormatter NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private static final long MAX_PAGE_SIZE = 100L;

    @Resource
    private AgentSessionMapper sessionMapper;

    @Resource
    private AgentMessageMapper messageMapper;

    @Resource
    private LlmClient llmClient;

    @Resource
    private SessionMemoryStore memoryStore;

    @Override
    public SessionVO create(String title) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        AgentSession session = new AgentSession();
        session.setSessionNo("AS" + LocalDateTime.now().format(NO_FORMATTER)
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000)));
        session.setUserId(loginUser.getId());
        session.setSessionTitle(StringUtils.hasText(title) ? title.trim() : "新会话");
        session.setModelName(llmClient.modelName());
        session.setStatus(0);
        sessionMapper.insert(session);
        return toVO(session, 0);
    }

    @Override
    public PageResult<SessionVO> page(SessionQueryDTO query) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        long pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1L : query.getPageNum();
        long pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 10L : Math.min(query.getPageSize(), MAX_PAGE_SIZE);

        LambdaQueryWrapper<AgentSession> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(AgentSession::getUserId, loginUser.getId())
                .eq(AgentSession::getStatus, 0);
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.like(AgentSession::getSessionTitle, query.getKeyword().trim());
        }
        wrapper.orderByDesc(AgentSession::getUpdateTime).orderByDesc(AgentSession::getId);

        Page<AgentSession> page = sessionMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<SessionVO> list = page.getRecords().stream()
                .map(item -> toVO(item, countMessages(item.getId())))
                .toList();
        return PageResult.of(page.getTotal(), pageNum, pageSize, list);
    }

    @Override
    public void rename(Long id, String title) {
        AgentSession session = requireOwned(id);
        session.setSessionTitle(title.trim());
        sessionMapper.updateById(session);
    }

    @Override
    public void delete(Long id) {
        requireOwned(id);
        sessionMapper.deleteById(id);
        // 同步清理短期记忆，避免已删除会话的上下文残留
        memoryStore.clear(id);
    }

    @Override
    public List<MessageVO> messages(Long id) {
        requireOwned(id);
        return messageMapper.selectList(new LambdaQueryWrapper<AgentMessage>()
                        .eq(AgentMessage::getSessionId, id)
                        .orderByAsc(AgentMessage::getCreateTime)
                        .orderByAsc(AgentMessage::getId))
                .stream()
                .map(this::toMessageVO)
                .toList();
    }

    @Override
    public AgentSession requireOwned(Long id) {
        LoginUser loginUser = SecurityUtils.requireLogin();
        AgentSession session = id == null ? null : sessionMapper.selectById(id);
        if (session == null || !loginUser.getId().equals(session.getUserId())) {
            throw new BusinessException(ResultCode.NOT_FOUND, "会话不存在");
        }
        return session;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveMessage(Long sessionId, String role, String content, Integer tokenCount) {
        AgentMessage message = new AgentMessage();
        message.setSessionId(sessionId);
        message.setRole(role);
        message.setContent(content);
        message.setTokenCount(tokenCount);
        messageMapper.insert(message);

        // 刷新会话更新时间，保证历史会话按最近使用排序
        AgentSession session = new AgentSession();
        session.setId(sessionId);
        session.setUpdateTime(LocalDateTime.now());
        sessionMapper.updateById(session);
        return message.getId();
    }

    private long countMessages(Long sessionId) {
        return messageMapper.selectCount(new LambdaQueryWrapper<AgentMessage>()
                .eq(AgentMessage::getSessionId, sessionId));
    }

    private SessionVO toVO(AgentSession session, long messageCount) {
        SessionVO vo = new SessionVO();
        vo.setId(session.getId());
        vo.setSessionNo(session.getSessionNo());
        vo.setTitle(session.getSessionTitle());
        vo.setModelName(session.getModelName());
        vo.setMessageCount((int) messageCount);
        vo.setCreateTime(session.getCreateTime());
        vo.setUpdateTime(session.getUpdateTime());
        return vo;
    }

    private MessageVO toMessageVO(AgentMessage message) {
        MessageVO vo = new MessageVO();
        vo.setId(message.getId());
        vo.setRole(message.getRole());
        vo.setContent(message.getContent());
        vo.setTokenCount(message.getTokenCount());
        vo.setCreateTime(message.getCreateTime());
        return vo;
    }
}
