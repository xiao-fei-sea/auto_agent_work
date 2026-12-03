package com.office.ai.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.office.ai.entity.AgentStep;

/**
 * Agent 步骤 Mapper（W3.2.1 / W4.2.1）。
 */
public interface AgentStepMapper extends BaseMapper<AgentStep> {

    /** 查询某次执行的步骤，按序号升序 */
    @Select("SELECT * FROM agent_step WHERE execution_id = #{executionId} AND deleted = 0 ORDER BY step_no ASC")
    List<AgentStep> selectByExecution(@Param("executionId") Long executionId);
}
