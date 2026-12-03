package com.office.ai.service;

import java.util.List;

import com.office.ai.dto.SessionQueryDTO;
import com.office.ai.entity.AgentSession;
import com.office.common.result.PageResult;
import com.office.ai.vo.MessageVO;
import com.office.ai.vo.SessionVO;

/**
 * Agent 会话服务（W3.2.2）。
 *
 * <p>所有查询与变更均校验会话归属，仅本人可访问。</p>
 */
public interface AgentSessionService {

    /** 新建会话 */
    SessionVO create(String title);

    /** 历史会话分页（按更新时间倒序） */
    PageResult<SessionVO> page(SessionQueryDTO query);

    /** 修改会话标题 */
    void rename(Long id, String title);

    /** 删除会话（逻辑删除） */
    void delete(Long id);

    /** 会话消息列表（按时间升序） */
    List<MessageVO> messages(Long id);

    /** 获取并校验会话归属，供对话/执行服务复用 */
    AgentSession requireOwned(Long id);

    /** 保存消息并返回主键 */
    Long saveMessage(Long sessionId, String role, String content, Integer tokenCount);
}
