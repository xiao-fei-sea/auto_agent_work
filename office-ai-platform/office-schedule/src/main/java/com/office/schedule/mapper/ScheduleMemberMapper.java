package com.office.schedule.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.office.schedule.entity.ScheduleMember;

public interface ScheduleMemberMapper extends BaseMapper<ScheduleMember> {

    /**
     * 物理删除日程的参与人。
     *
     * <p>schedule_member 存在 (schedule_id, user_id) 唯一键，逻辑删除会残留占位行导致重新添加失败。</p>
     */
    @Delete("DELETE FROM schedule_member WHERE schedule_id = #{scheduleId}")
    int deleteByScheduleIdPhysically(@Param("scheduleId") Long scheduleId);
}
