package com.office.admin.service;

import java.util.List;

import com.office.admin.vo.AgentStatsVO;
import com.office.admin.vo.DashboardStatsVO;
import com.office.admin.vo.MemberWorkloadVO;
import com.office.admin.vo.StatsOverviewVO;
import com.office.admin.vo.TaskStatsVO;
import com.office.admin.vo.TrendStatsVO;

/**
 * 统计服务（W2.5.1 / W2.5.2 / W7.1.1）。
 */
public interface StatisticsService {

    /** 当前登录人的工作台统计 */
    DashboardStatsVO dashboard();

    /** 所属部门成员任务量统计（超管按本人部门，W2.5.2） */
    List<MemberWorkloadVO> workload();

    /** 统计总览 8 项指标（W7.1.1） */
    StatsOverviewVO overview();

    /** 任务统计：状态、优先级、部门 Top5、完成率与逾期率（W7.1.1） */
    TaskStatsVO taskStats();

    /** Agent 统计：按 Agent 类型与工具调用 Top（W7.1.1） */
    AgentStatsVO agentStats();

    /** 趋势统计：最近 N 天任务新增/完成与 Agent 执行数（W7.1.1） */
    TrendStatsVO trend(int days);
}
