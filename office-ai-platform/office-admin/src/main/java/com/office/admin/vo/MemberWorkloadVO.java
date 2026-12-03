package com.office.admin.vo;

import lombok.Data;

/**
 * 部门成员任务量（GET /api/admin/statistics/workload，W2.5.2）。
 */
@Data
public class MemberWorkloadVO {

    private Long userId;

    private String userName;

    /** 负责的任务总数 */
    private Long total;

    /** 已完成数 */
    private Long done;

    /** 进行中/待开始数 */
    private Long pending;

    /** 逾期数 */
    private Long overdue;
}
