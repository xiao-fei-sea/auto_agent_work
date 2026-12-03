package com.office.schedule.vo;

import java.time.LocalDateTime;
import java.util.List;

import lombok.Data;

/**
 * 日程列表/详情响应（GET /api/schedule/calendar、GET /api/schedule/{id}，W2.3.2）。
 */
@Data
public class ScheduleVO {

    private Long id;

    private String title;

    private String content;

    private Long creatorId;

    private String creatorName;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private String location;

    private Integer scheduleType;

    private Integer status;

    private Integer memberCount;

    /** 参与人明细，仅详情接口返回 */
    private List<MemberVO> members;

    /** 当前登录人的参与状态：0 未响应 1 参加 2 不参加 */
    private Integer myAttendanceStatus;
}
