package com.office.ai.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.office.ai.entity.AgentStep;

/**
 * Agent 步骤 Mapper（W3.2.1 / W4.2.1）。
 *
 * <p>{@code agent_step} 的 {@code uk_idempotent_key} 保证同一幂等键只执行一次，
 * {@code uk_step_code(execution_id, step_code)} 保证同一次执行内步骤编码唯一。</p>
 */
public interface AgentStepMapper extends BaseMapper<AgentStep> {

    /** 查询某次执行的步骤，按序号升序 */
    @Select("SELECT * FROM agent_step WHERE execution_id = #{executionId} AND deleted = 0 ORDER BY step_no ASC")
    List<AgentStep> selectByExecution(@Param("executionId") Long executionId);

    /** 当前执行内最大步骤序号，无步骤返回 null */
    @Select("SELECT MAX(step_no) FROM agent_step WHERE execution_id = #{executionId} AND deleted = 0")
    Integer maxStepNo(@Param("executionId") Long executionId);

    /** 按幂等键查询步骤，用于计划落库时去重（W5.4.4） */
    @Select("SELECT * FROM agent_step WHERE idempotent_key = #{idempotentKey} AND deleted = 0 LIMIT 1")
    AgentStep selectByIdempotentKey(@Param("idempotentKey") String idempotentKey);

    /**
     * 步骤状态 CAS 更新：只有当前状态与期望值一致才更新，防止重复执行覆盖结果。
     *
     * @return 受影响行数，0 表示状态已被其他线程改变
     */
    @Update("UPDATE agent_step SET status = #{targetStatus}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{expectStatus} AND deleted = 0")
    int casStatus(@Param("id") Long id,
                  @Param("expectStatus") String expectStatus,
                  @Param("targetStatus") String targetStatus);
}
