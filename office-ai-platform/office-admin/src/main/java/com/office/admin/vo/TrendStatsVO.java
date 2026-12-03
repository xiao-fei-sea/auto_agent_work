package com.office.admin.vo;

import java.util.List;

import lombok.Data;

/**
 * 趋势统计（W7.1.1）：按天统计任务新增、任务完成与 Agent 执行数。
 */
@Data
public class TrendStatsVO {

    private List<TrendPoint> points;

    @Data
    public static class TrendPoint {

        /** 日期 yyyy-MM-dd */
        private String date;

        private Long taskCreated;

        /** 按 update_time 落在当天的已完成任务数（task_info 无完成时间字段） */
        private Long taskDone;

        private Long agentExecutions;
    }
}
