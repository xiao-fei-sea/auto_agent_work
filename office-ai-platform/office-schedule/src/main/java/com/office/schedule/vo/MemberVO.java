package com.office.schedule.vo;

import lombok.Data;

/**
 * 日程参与人响应（W2.3.3）。
 */
@Data
public class MemberVO {

    private Long userId;

    private String userName;

    /** 参与状态：0 未响应 1 参加 2 不参加 */
    private Integer attendanceStatus;
}
