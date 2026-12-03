package com.office.admin.vo;

import lombok.Data;

/**
 * 统计总览（W7.1.1）。
 *
 * <p>8 项核心指标：用户数、任务总量、任务完成率、任务逾期率、
 * Agent 执行数、执行成功率、工具调用次数、平均执行耗时。</p>
 */
@Data
public class StatsOverviewVO {

    private Long userCount;

    private Long taskTotal;

    /** 任务完成率（百分比，保留 1 位小数） */
    private Double taskDoneRate;

    /** 任务逾期率（未完成且已过截止时间的任务占全部任务的比例） */
    private Double taskOverdueRate;

    private Long agentExecutionCount;

    /** 执行成功率：SUCCESS 占已结束执行（SUCCESS/FAILED/CANCELLED）的比例 */
    private Double agentSuccessRate;

    private Long toolCallCount;

    /** 平均执行耗时（毫秒） */
    private Double avgExecutionDuration;
}
