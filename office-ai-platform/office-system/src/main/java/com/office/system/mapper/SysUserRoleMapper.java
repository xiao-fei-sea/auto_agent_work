package com.office.system.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.office.system.entity.SysUserRole;

public interface SysUserRoleMapper extends BaseMapper<SysUserRole> {

    /**
     * 物理删除用户的角色绑定。
     *
     * <p>sys_user_role 存在 (user_id, role_id) 唯一键，逻辑删除会残留占位行导致重新绑定失败，
     * 因此重新分配角色时使用物理删除（见 W2.1.3）。</p>
     */
    @Delete("DELETE FROM sys_user_role WHERE user_id = #{userId}")
    int deleteByUserIdPhysically(@Param("userId") Long userId);
}
