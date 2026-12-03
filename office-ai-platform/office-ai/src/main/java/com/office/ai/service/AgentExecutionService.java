package com.office.ai.service;

import com.office.ai.dto.ExecuteDTO;
import com.office.ai.vo.ExecutionSubmitVO;

/**
 * Agent 执行服务（W4.4.3）。
 */
public interface AgentExecutionService {

    /**
     * 提交并同步执行用户需求：规划 → 校验 → 落库 → 按 DAG 调度，返回执行结果概况。
     */
    ExecutionSubmitVO submit(ExecuteDTO dto);
}
