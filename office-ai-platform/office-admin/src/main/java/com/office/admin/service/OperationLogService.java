package com.office.admin.service;

import com.office.admin.dto.OperationLogQueryDTO;
import com.office.admin.vo.OperationLogVO;
import com.office.common.result.PageResult;

/**
 * 操作日志查询服务（W7.1.4）。
 */
public interface OperationLogService {

    /**
     * 按模块、操作人、状态、时间范围分页查询操作日志。
     */
    PageResult<OperationLogVO> page(OperationLogQueryDTO query);
}
