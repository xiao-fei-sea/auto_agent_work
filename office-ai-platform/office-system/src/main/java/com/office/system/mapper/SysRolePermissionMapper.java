package com.office.system.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.office.system.entity.SysRolePermission;

public interface SysRolePermissionMapper extends BaseMapper<SysRolePermission> {

    /**
     * 物理删除角色的权限点绑定。
     *
     * <p>sys_role_permission 存在 (role_id, permission_id) 唯一键，逻辑删除会残留占位行
     * 导致重新授权失败，因此分配权限点时使用物理删除（见 W2.1.6）。</p>
     */
    @Delete("DELETE FROM sys_role_permission WHERE role_id = #{roleId}")
    int deleteByRoleIdPhysically(@Param("roleId") Long roleId);
}
