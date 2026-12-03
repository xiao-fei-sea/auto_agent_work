package com.office.admin.service.impl;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.office.admin.dto.OperationLogQueryDTO;
import com.office.admin.service.OperationLogService;
import com.office.admin.vo.OperationLogVO;
import com.office.common.result.PageResult;

import jakarta.annotation.Resource;

/**
 * 操作日志查询服务实现（W7.1.4）。
 *
 * <p>日志表与管理模块的其他统计一样使用 {@link JdbcTemplate} 直查，
 * 通过 LEFT JOIN 用户表补出操作人姓名，避免引入系统模块的 Mapper。</p>
 */
@Service
public class OperationLogServiceImpl implements OperationLogService {

    private static final long MAX_PAGE_SIZE = 100L;

    private static final String BASE_FROM = " FROM sys_operation_log l "
            + "LEFT JOIN sys_user u ON u.id = l.operator_id WHERE l.deleted = 0";

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Override
    public PageResult<OperationLogVO> page(OperationLogQueryDTO query) {
        long pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1L : query.getPageNum();
        long pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 10L : Math.min(query.getPageSize(), MAX_PAGE_SIZE);

        List<Object> params = new ArrayList<>();
        String where = buildWhere(query, params);

        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*)" + BASE_FROM + where,
                Long.class, params.toArray());
        long totalValue = total == null ? 0L : total;

        List<Object> listParams = new ArrayList<>(params);
        listParams.add(pageSize);
        listParams.add((pageNum - 1) * pageSize);
        List<OperationLogVO> list = jdbcTemplate.query(
                "SELECT l.id, l.operator_id, COALESCE(u.real_name, u.username) AS operator_name, "
                        + "l.module, l.operation, l.method, l.request_url, l.request_params, l.response_data, "
                        + "l.ip, l.duration, l.status, "
                        + "DATE_FORMAT(l.create_time, '%Y-%m-%d %H:%i:%s') AS create_time"
                        + BASE_FROM + where + " ORDER BY l.id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> {
                    OperationLogVO vo = new OperationLogVO();
                    vo.setId(rs.getLong("id"));
                    long operatorId = rs.getLong("operator_id");
                    vo.setOperatorId(rs.wasNull() ? null : operatorId);
                    vo.setOperatorName(rs.getString("operator_name"));
                    vo.setModule(rs.getString("module"));
                    vo.setOperation(rs.getString("operation"));
                    vo.setMethod(rs.getString("method"));
                    vo.setRequestUrl(rs.getString("request_url"));
                    vo.setRequestParams(rs.getString("request_params"));
                    vo.setResponseData(rs.getString("response_data"));
                    vo.setIp(rs.getString("ip"));
                    long duration = rs.getLong("duration");
                    vo.setDuration(rs.wasNull() ? null : duration);
                    vo.setStatus(rs.getInt("status"));
                    vo.setCreateTime(rs.getString("create_time"));
                    return vo;
                }, listParams.toArray());

        return PageResult.of(totalValue, pageNum, pageSize, list);
    }

    private String buildWhere(OperationLogQueryDTO query, List<Object> params) {
        StringBuilder where = new StringBuilder();
        if (StringUtils.hasText(query.getModule())) {
            where.append(" AND l.module LIKE ?");
            params.add("%" + query.getModule().trim() + "%");
        }
        if (StringUtils.hasText(query.getOperator())) {
            where.append(" AND (u.username LIKE ? OR u.real_name LIKE ?)");
            String keyword = "%" + query.getOperator().trim() + "%";
            params.add(keyword);
            params.add(keyword);
        }
        if (query.getStatus() != null) {
            where.append(" AND l.status = ?");
            params.add(query.getStatus());
        }
        if (query.getStartTime() != null) {
            where.append(" AND l.create_time >= ?");
            params.add(Timestamp.valueOf(query.getStartTime()));
        }
        if (query.getEndTime() != null) {
            where.append(" AND l.create_time <= ?");
            params.add(Timestamp.valueOf(query.getEndTime()));
        }
        return where.toString();
    }
}
