package com.office.admin.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.office.admin.service.StatisticsService;
import com.office.admin.vo.ActivityVO;
import com.office.admin.vo.AgentStatsVO;
import com.office.admin.vo.DashboardStatsVO;
import com.office.admin.vo.MemberWorkloadVO;
import com.office.admin.vo.StatsOverviewVO;
import com.office.admin.vo.TaskStatsVO;
import com.office.admin.vo.TrendStatsVO;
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

    // ---------------- 数据分析聚合（W7.1.1） ----------------

    @Override
    public StatsOverviewVO overview() {
        StatsOverviewVO vo = new StatsOverviewVO();
        long userCount = count("SELECT COUNT(*) FROM sys_user WHERE deleted = 0 AND status = 1");
        long taskTotal = count("SELECT COUNT(*) FROM task_info WHERE deleted = 0");
        long taskDone = count("SELECT COUNT(*) FROM task_info WHERE deleted = 0 AND status = 2");
        long taskOverdue = count("SELECT COUNT(*) FROM task_info WHERE deleted = 0 AND status IN (0, 1) "
                + "AND deadline IS NOT NULL AND deadline < NOW()");
        long executionTotal = count("SELECT COUNT(*) FROM agent_execution WHERE deleted = 0");
        long executionSuccess = count("SELECT COUNT(*) FROM agent_execution WHERE deleted = 0 AND status = 'SUCCESS'");
        long executionFinished = count("SELECT COUNT(*) FROM agent_execution WHERE deleted = 0 "
                + "AND status IN ('SUCCESS', 'FAILED', 'CANCELLED')");
        long toolCallCount = count("SELECT COUNT(*) FROM agent_tool_call WHERE deleted = 0");
        Double avgDuration = jdbcTemplate.queryForObject(
                "SELECT AVG(TIMESTAMPDIFF(MICROSECOND, start_time, end_time) / 1000.0) FROM agent_execution "
                        + "WHERE deleted = 0 AND start_time IS NOT NULL AND end_time IS NOT NULL", Double.class);

        vo.setUserCount(userCount);
        vo.setTaskTotal(taskTotal);
        vo.setTaskDoneRate(percent(taskDone, taskTotal));
        vo.setTaskOverdueRate(percent(taskOverdue, taskTotal));
        vo.setAgentExecutionCount(executionTotal);
        vo.setAgentSuccessRate(percent(executionSuccess, executionFinished));
        vo.setToolCallCount(toolCallCount);
        vo.setAvgExecutionDuration(avgDuration == null ? 0.0 : round1(avgDuration));
        return vo;
    }

    @Override
    public TaskStatsVO taskStats() {
        TaskStatsVO vo = new TaskStatsVO();
        Map<Integer, Long> statusMap = new HashMap<>();
        jdbcTemplate.query("SELECT status, COUNT(*) AS total FROM task_info WHERE deleted = 0 GROUP BY status",
                rs -> {
                    statusMap.put(rs.getInt("status"), rs.getLong("total"));
                });
        List<TaskStatsVO.NameValue> statusCounts = new ArrayList<>();
        String[] statusNames = {"待开始", "进行中", "已完成", "已取消"};
        for (int i = 0; i < statusNames.length; i++) {
            statusCounts.add(new TaskStatsVO.NameValue(statusNames[i], statusMap.getOrDefault(i, 0L)));
        }
        vo.setStatusCounts(statusCounts);

        Map<Integer, Long> priorityMap = new HashMap<>();
        jdbcTemplate.query("SELECT priority, COUNT(*) AS total FROM task_info WHERE deleted = 0 GROUP BY priority",
                rs -> {
                    priorityMap.put(rs.getInt("priority"), rs.getLong("total"));
                });
        List<TaskStatsVO.NameValue> priorityCounts = new ArrayList<>();
        String[] priorityNames = {"低", "中", "高"};
        for (int i = 0; i < priorityNames.length; i++) {
            priorityCounts.add(new TaskStatsVO.NameValue(priorityNames[i], priorityMap.getOrDefault(i, 0L)));
        }
        vo.setPriorityCounts(priorityCounts);

        vo.setDeptTop(jdbcTemplate.query(
                "SELECT COALESCE(d.dept_name, '未分配') AS name, COUNT(*) AS total FROM task_info t "
                        + "LEFT JOIN sys_dept d ON d.id = t.dept_id WHERE t.deleted = 0 "
                        + "GROUP BY t.dept_id, d.dept_name ORDER BY total DESC LIMIT 5",
                (rs, rowNum) -> new TaskStatsVO.NameValue(rs.getString("name"), rs.getLong("total"))));

        long total = count("SELECT COUNT(*) FROM task_info WHERE deleted = 0");
        long done = count("SELECT COUNT(*) FROM task_info WHERE deleted = 0 AND status = 2");
        long overdue = count("SELECT COUNT(*) FROM task_info WHERE deleted = 0 AND status IN (0, 1) "
                + "AND deadline IS NOT NULL AND deadline < NOW()");
        vo.setDoneRate(percent(done, total));
        vo.setOverdueRate(percent(overdue, total));
        return vo;
    }

    @Override
    public AgentStatsVO agentStats() {
        AgentStatsVO vo = new AgentStatsVO();
        vo.setAgentTypes(jdbcTemplate.query(
                "SELECT agent_type, COUNT(*) AS total, "
                        + "SUM(CASE WHEN status = 'SUCCESS' THEN 1 ELSE 0 END) AS ok, "
                        + "AVG(CASE WHEN start_time IS NOT NULL AND end_time IS NOT NULL "
                        + "THEN TIMESTAMPDIFF(MICROSECOND, start_time, end_time) / 1000.0 END) AS avg_ms "
                        + "FROM agent_step WHERE deleted = 0 AND agent_type IS NOT NULL "
                        + "GROUP BY agent_type ORDER BY total DESC",
                (rs, rowNum) -> {
                    AgentStatsVO.AgentTypeItem item = new AgentStatsVO.AgentTypeItem();
                    item.setAgentType(rs.getString("agent_type"));
                    long total = rs.getLong("total");
                    long ok = rs.getLong("ok");
                    item.setStepCount(total);
                    item.setSuccessCount(ok);
                    item.setSuccessRate(percent(ok, total));
                    double avg = rs.getDouble("avg_ms");
                    item.setAvgDuration(rs.wasNull() ? 0.0 : round1(avg));
                    return item;
                }));

        vo.setToolTop(jdbcTemplate.query(
                "SELECT tool_name, COUNT(*) AS total, "
                        + "SUM(CASE WHEN status = 'SUCCESS' THEN 1 ELSE 0 END) AS ok, "
                        + "AVG(duration) AS avg_ms FROM agent_tool_call WHERE deleted = 0 "
                        + "GROUP BY tool_name ORDER BY total DESC LIMIT 10",
                (rs, rowNum) -> {
                    AgentStatsVO.ToolItem item = new AgentStatsVO.ToolItem();
                    item.setToolName(rs.getString("tool_name"));
                    long total = rs.getLong("total");
                    long ok = rs.getLong("ok");
                    item.setCallCount(total);
                    item.setSuccessRate(percent(ok, total));
                    double avg = rs.getDouble("avg_ms");
                    item.setAvgDuration(rs.wasNull() ? 0.0 : round1(avg));
                    return item;
                }));
        return vo;
    }

    @Override
    public TrendStatsVO trend(int days) {
        int span = Math.min(Math.max(days, 1), 30);
        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(span - 1L);
        Timestamp startTime = Timestamp.valueOf(start.atStartOfDay());

        Map<String, Long> created = dailyCount(
                "SELECT DATE_FORMAT(create_time, '%Y-%m-%d') AS d, COUNT(*) AS total FROM task_info "
                        + "WHERE deleted = 0 AND create_time >= ? GROUP BY d", startTime);
        // task_info 无完成时间字段，已完成任务的 update_time 作为完成时间近似
        Map<String, Long> done = dailyCount(
                "SELECT DATE_FORMAT(update_time, '%Y-%m-%d') AS d, COUNT(*) AS total FROM task_info "
                        + "WHERE deleted = 0 AND status = 2 AND update_time >= ? GROUP BY d", startTime);
        Map<String, Long> executions = dailyCount(
                "SELECT DATE_FORMAT(create_time, '%Y-%m-%d') AS d, COUNT(*) AS total FROM agent_execution "
                        + "WHERE deleted = 0 AND create_time >= ? GROUP BY d", startTime);

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        List<TrendStatsVO.TrendPoint> points = new ArrayList<>();
        for (int i = 0; i < span; i++) {
            String date = start.plusDays(i).format(formatter);
            TrendStatsVO.TrendPoint point = new TrendStatsVO.TrendPoint();
            point.setDate(date);
            point.setTaskCreated(created.getOrDefault(date, 0L));
            point.setTaskDone(done.getOrDefault(date, 0L));
            point.setAgentExecutions(executions.getOrDefault(date, 0L));
            points.add(point);
        }
        TrendStatsVO vo = new TrendStatsVO();
        vo.setPoints(points);
        return vo;
    }

    private Map<String, Long> dailyCount(String sql, Timestamp startTime) {
        Map<String, Long> result = new HashMap<>();
        jdbcTemplate.query(sql, rs -> {
            result.put(rs.getString("d"), rs.getLong("total"));
        }, startTime);
        return result;
    }

    /** 百分比，分母为 0 时返回 0.0 */
    private Double percent(long part, long total) {
        if (total <= 0) {
            return 0.0;
        }
        return BigDecimal.valueOf(part * 100.0 / total).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private double round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).doubleValue();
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
