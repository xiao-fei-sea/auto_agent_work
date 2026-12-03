package com.office.admin.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.office.admin.service.StatisticsService;
import com.office.admin.vo.AgentStatsVO;
import com.office.admin.vo.DashboardStatsVO;
import com.office.admin.vo.MemberWorkloadVO;
import com.office.admin.vo.StatsOverviewVO;
import com.office.admin.vo.TaskStatsVO;
import com.office.admin.vo.TrendStatsVO;
import com.office.common.result.Result;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.annotation.Resource;

/**
 * 工作台统计接口（W2.5.1）。
 */
@Tag(name = "数据统计")
@RestController
@RequestMapping("/api/admin/statistics")
public class StatisticsController {

    @Resource
    private StatisticsService statisticsService;

    @Operation(summary = "工作台统计", description = "登录即可访问，返回本人待办/完成/逾期、本周日程、部门完成率与最近动态")
    @GetMapping
    public Result<DashboardStatsVO> dashboard() {
        return Result.success(statisticsService.dashboard());
    }

    @Operation(summary = "部门成员任务量", description = "按成员统计任务总量/完成/进行中/逾期；需 stats:view")
    @GetMapping("/workload")
    @PreAuthorize("hasPermission('stats:view')")
    public Result<List<MemberWorkloadVO>> workload() {
        return Result.success(statisticsService.workload());
    }

    // ---------------- 数据分析（W7.1.1） ----------------

    @Operation(summary = "统计总览", description = "8 项核心指标：用户数、任务总量、完成率、逾期率、执行数、成功率、工具调用、平均耗时")
    @GetMapping("/overview")
    @PreAuthorize("hasPermission('stats:view')")
    public Result<StatsOverviewVO> overview() {
        return Result.success(statisticsService.overview());
    }

    @Operation(summary = "任务统计", description = "任务状态分布、优先级分布、部门 Top5、完成率与逾期率")
    @GetMapping("/task")
    @PreAuthorize("hasPermission('stats:view')")
    public Result<TaskStatsVO> taskStats() {
        return Result.success(statisticsService.taskStats());
    }

    @Operation(summary = "Agent 统计", description = "按 Agent 类型的步骤数、成功率、平均耗时与工具调用 Top10")
    @GetMapping("/agent")
    @PreAuthorize("hasPermission('stats:view')")
    public Result<AgentStatsVO> agentStats() {
        return Result.success(statisticsService.agentStats());
    }

    @Operation(summary = "趋势统计", description = "最近 N 天（1～30）每日任务新增、任务完成与 Agent 执行数")
    @GetMapping("/trend")
    @PreAuthorize("hasPermission('stats:view')")
    public Result<TrendStatsVO> trend(@RequestParam(defaultValue = "7") int days) {
        return Result.success(statisticsService.trend(days));
    }
}
