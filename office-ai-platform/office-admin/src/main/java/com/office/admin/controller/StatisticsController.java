package com.office.admin.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.office.admin.service.StatisticsService;
import com.office.admin.vo.DashboardStatsVO;
import com.office.admin.vo.MemberWorkloadVO;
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
}
