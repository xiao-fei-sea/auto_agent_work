package com.office.admin.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.office.admin.service.StatisticsService;
import com.office.admin.vo.ActivityVO;
import com.office.admin.vo.DashboardStatsVO;
import com.office.admin.vo.MemberWorkloadVO;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;

import jakarta.annotation.Resource;

/**
 * 统计服务实现（W2.5.1）。
 *
 * <p>采用聚合 SQL 直接统计，避免把多模块的 Mapper 引入管理模块，
 * 也避免把大列表加载到内存再计算。</p>
 */
@Service
public class StatisticsServiceImpl implements StatisticsService {

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Override
    public DashboardStatsVO dashboard() {
        LoginUser user = SecurityUtils.requireLogin();
        Long deptId = user.getDeptId() != null ? user.getDeptId() : -1L;

        DashboardStatsVO vo = new DashboardStatsVO();
        vo.setTodoCount(count("SELECT COUNT(*) FROM task_info WHERE deleted = 0 AND assignee_id = ? AND status IN (0, 1)",
                user.getId()));
        vo.setDoneCount(count("SELECT COUNT(*) FROM task_info WHERE deleted = 0 AND assignee_id = ? AND status = 2",
                user.getId()));
        vo.setOverdueCount(count("SELECT COUNT(*) FROM task_info WHERE deleted = 0 AND assignee_id = ? "
                + "AND status IN (0, 1) AND deadline IS NOT NULL AND deadline < NOW()", user.getId()));

        LocalDate today = LocalDate.now();
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);
        vo.setWeekScheduleCount(count("SELECT COUNT(*) FROM schedule_info s WHERE s.deleted = 0 AND s.status = 0 "
                        + "AND s.start_time >= ? AND s.start_time <= ? AND (s.creator_id = ? OR EXISTS "
                        + "(SELECT 1 FROM schedule_member m WHERE m.schedule_id = s.id AND m.user_id = ? AND m.deleted = 0))",
                Timestamp.valueOf(weekStart.atStartOfDay()),
                Timestamp.valueOf(weekEnd.atTime(LocalTime.MAX)),
                user.getId(), user.getId()));

        Long total = count("SELECT COUNT(*) FROM task_info WHERE deleted = 0 AND dept_id = ?", deptId);
        Long done = count("SELECT COUNT(*) FROM task_info WHERE deleted = 0 AND dept_id = ? AND status = 2", deptId);
        vo.setDeptTaskTotal(total);
        vo.setDeptTaskDone(done);
        vo.setDeptCompletionRate(total == 0 ? 0.0
                : BigDecimal.valueOf(done * 100.0 / total).setScale(1, RoundingMode.HALF_UP).doubleValue());

        vo.setRecentActivities(recentActivities());
        return vo;
    }

    @Override
    public List<MemberWorkloadVO> workload() {
        LoginUser user = SecurityUtils.requireLogin();
        Long deptId = user.getDeptId() != null ? user.getDeptId() : -1L;
        return jdbcTemplate.query(
                "SELECT u.id, COALESCE(u.real_name, u.username) AS user_name, "
                        + "COUNT(t.id) AS total, "
                        + "COALESCE(SUM(CASE WHEN t.status = 2 THEN 1 ELSE 0 END), 0) AS done, "
                        + "COALESCE(SUM(CASE WHEN t.status IN (0, 1) THEN 1 ELSE 0 END), 0) AS pending, "
                        + "COALESCE(SUM(CASE WHEN t.status IN (0, 1) AND t.deadline < NOW() THEN 1 ELSE 0 END), 0) AS overdue "
                        + "FROM sys_user u LEFT JOIN task_info t ON t.assignee_id = u.id AND t.deleted = 0 "
                        + "WHERE u.deleted = 0 AND u.status = 1 AND u.dept_id = ? "
                        + "GROUP BY u.id, u.real_name, u.username ORDER BY total DESC, u.id ASC",
                (rs, rowNum) -> {
                    MemberWorkloadVO vo = new MemberWorkloadVO();
                    vo.setUserId(rs.getLong("id"));
                    vo.setUserName(rs.getString("user_name"));
                    vo.setTotal(rs.getLong("total"));
                    vo.setDone(rs.getLong("done"));
                    vo.setPending(rs.getLong("pending"));
                    vo.setOverdue(rs.getLong("overdue"));
                    return vo;
                }, deptId);
    }

    private Long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

    private List<ActivityVO> recentActivities() {
        return jdbcTemplate.query(
                "SELECT r.id, r.operation_type, r.new_value, r.operation_time, "
                        + "COALESCE(u.real_name, u.username) AS operator_name "
                        + "FROM task_record r LEFT JOIN sys_user u ON u.id = r.operator_id "
                        + "WHERE r.deleted = 0 ORDER BY r.operation_time DESC, r.id DESC LIMIT 5",
                (rs, rowNum) -> {
                    ActivityVO activity = new ActivityVO();
                    activity.setId(rs.getLong("id"));
                    activity.setOperationType(rs.getString("operation_type"));
                    activity.setContent(rs.getString("new_value"));
                    activity.setOperatorName(rs.getString("operator_name"));
                    Timestamp time = rs.getTimestamp("operation_time");
                    activity.setOperationTime(time == null ? null : time.toLocalDateTime());
                    return activity;
                });
    }
}
