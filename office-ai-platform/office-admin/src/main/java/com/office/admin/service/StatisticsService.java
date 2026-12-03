package com.office.admin.service;

import java.util.List;

import com.office.admin.vo.DashboardStatsVO;
import com.office.admin.vo.MemberWorkloadVO;

/**
 * 统计服务（W2.5.1 / W2.5.2）。
 */
public interface StatisticsService {

    /** 当前登录人的工作台统计 */
    DashboardStatsVO dashboard();

    /** 所属部门成员任务量统计（超管按本人部门，W2.5.2） */
    List<MemberWorkloadVO> workload();
}
