package com.office.ai.vo;

import lombok.Data;

/**
 * AI 对话响应（W3.2.3）。
 */
@Data
public class ChatVO {

    private Long sessionId;

    /** 助手回复消息 ID */
    private Long messageId;

    private String reply;

    private String modelName;

    /** 是否由离线规则引擎生成（未配置模型密钥或模型不可用时为 true） */
    private boolean offline;
}
