package com.office.schedule.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 日程实体（schedule_info，W2.3.1）。
 */
@Data
@TableName("schedule_info")
public class ScheduleInfo {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private String content;

    private Long creatorId;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private String location;

    /** 类型：0 普通 1 会议 */
    private Integer scheduleType;

    /** 状态：0 正常 1 已取消 2 已完成 */
    private Integer status;

    private Long agentExecutionId;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
