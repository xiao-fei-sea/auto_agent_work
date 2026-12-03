package com.office.ai.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.office.ai.entity.AgentToolCall;

/**
 * Agent 工具调用记录 Mapper（W3.3.6 / W4.4.4）。
 */
public interface AgentToolCallMapper extends BaseMapper<AgentToolCall> {

    /** 查询某次执行的全部工具调用，按调用顺序升序 */
    @Select("SELECT * FROM agent_tool_call WHERE execution_id = #{executionId} AND deleted = 0 ORDER BY id ASC")
    List<AgentToolCall> selectByExecution(@Param("executionId") Long executionId);
}
