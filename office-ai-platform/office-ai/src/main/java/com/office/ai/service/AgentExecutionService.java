package com.office.ai.service;

import com.office.ai.dto.ExecuteDTO;
import com.office.ai.dto.ExecutionQueryDTO;
import com.office.ai.vo.ExecutionDetailVO;
import com.office.ai.vo.ExecutionItemVO;
import com.office.ai.vo.ExecutionSubmitVO;
import com.office.common.result.PageResult;

/**
 * Agent 执行服务（W4.4.3 / W4.4.4）。
 */
public interface AgentExecutionService {

    /**
     * 提交并同步执行用户需求：规划 → 校验 → 落库 → 按 DAG 调度，返回执行结果概况。
     */
    ExecutionSubmitVO submit(ExecuteDTO dto);

    /** 执行详情：执行概况 + 全部步骤 + 工具调用明细，仅本人或超管可见 */
    ExecutionDetailVO detail(Long id);

    /** 执行历史分页（当前用户，按创建时间倒序） */
    PageResult<ExecutionItemVO> page(ExecutionQueryDTO query);
}
