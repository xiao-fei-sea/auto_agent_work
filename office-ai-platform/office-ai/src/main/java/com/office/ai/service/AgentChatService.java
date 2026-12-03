package com.office.ai.service;

import com.office.ai.dto.ChatDTO;
import com.office.ai.vo.ChatVO;

/**
 * AI 对话服务（W3.2.3）。
 */
public interface AgentChatService {

    /**
     * 处理一轮对话：落库用户消息 → 模型或离线规则引擎生成回复 → 落库助手消息。
     */
    ChatVO chat(ChatDTO dto);
}
