package com.office.ai.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.office.ai.entity.AgentExecution;

/**
 * Agent 执行主表 Mapper（W3.2.1 / W4.2.1 / W5.3.3）。
 */
public interface AgentExecutionMapper extends BaseMapper<AgentExecution> {

    /**
     * 状态 CAS 更新（W5.3.3）：仅当数据库当前状态与期望值一致时才更新，防止并发覆盖。
     *
     * @return 受影响行数，0 表示状态已被其他线程改变
     */
    @Update("UPDATE agent_execution SET status = #{targetStatus}, update_time = NOW() "
            + "WHERE id = #{id} AND status = #{expectStatus} AND deleted = 0")
    int casStatus(@Param("id") Long id,
                  @Param("expectStatus") String expectStatus,
                  @Param("targetStatus") String targetStatus);

    /** 查询指定状态数量（统计接口使用） */
    @Select("SELECT COUNT(*) FROM agent_execution WHERE deleted = 0 AND status = #{status}")
    long countByStatus(@Param("status") String status);

    /**
     * 更新执行进度计数（W4.2.1）：总步骤数、成功步骤数、失败步骤数。
     *
     * @return 受影响行数
     */
    @Update("UPDATE agent_execution SET total_steps = #{totalSteps}, success_steps = #{successSteps}, "
            + "failed_steps = #{failedSteps}, update_time = NOW() "
            + "WHERE id = #{id} AND deleted = 0")
    int updateCounters(@Param("id") Long id,
                       @Param("totalSteps") Integer totalSteps,
                       @Param("successSteps") Integer successSteps,
                       @Param("failedSteps") Integer failedSteps);
}
