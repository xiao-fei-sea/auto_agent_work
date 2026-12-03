package com.office.ai.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 消息通知实体（notification，W3.3.4 通知工具使用）。
 */
@Data
@TableName("notification")
public class Notification {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long receiverId;

    /** 0 表示系统发送 */
    private Long senderId;

    private String title;

    private String content;

    /** TASK / SCHEDULE / APPROVAL / SYSTEM */
    private String notifyType;

    private Long refId;

    private Integer isRead;

    /** 0 人工 1 Agent 自动 */
    private Integer sendSource;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
