package com.office.admin.vo;

import java.util.List;

import lombok.Data;

/**
 * 工作台统计响应（GET /api/admin/statistics，W2.5.1 基础版）。
 *
 * <p>数据范围：待办/完成/逾期为「本人负责的任务」，部门完成率为「本人所属部门」，
 * 本周日程为「本人创建或参与的日程」。</p>
 */
@Data
public class DashboardStatsVO {

    /** 我的待办（待开始 + 进行中） */
    private Long todoCount;

    /** 我的已完成任务 */
    private Long doneCount;

    /** 我的逾期任务（未完成且已过截止时间） */
    private Long overdueCount;

    /** 本周日程数 */
    private Long weekScheduleCount;

    /** 所属部门任务总数 */
    private Long deptTaskTotal;

    /** 所属部门已完成任务数 */
    private Long deptTaskDone;

    /** 部门完成率（0-100，保留一位小数） */
    private Double deptCompletionRate;

    /** 最近 5 条任务动态 */
    private List<ActivityVO> recentActivities;
}
