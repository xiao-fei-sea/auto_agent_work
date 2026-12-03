package com.office.system.service.impl;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;
import com.office.system.entity.SysDept;
import com.office.system.entity.SysPermission;
import com.office.system.entity.SysRole;
import com.office.system.entity.SysRolePermission;
import com.office.system.entity.SysUser;
import com.office.system.entity.SysUserRole;
import com.office.system.mapper.SysDeptMapper;
import com.office.system.mapper.SysPermissionMapper;
import com.office.system.mapper.SysRoleMapper;
import com.office.system.mapper.SysRolePermissionMapper;
import com.office.system.mapper.SysUserMapper;
import com.office.system.mapper.SysUserRoleMapper;
import com.office.system.service.SysUserService;
import com.office.system.vo.UserInfoVO;

import jakarta.annotation.Resource;

/**
 * 系统用户服务实现（W1.3.3 / W1.3.4）。
 *
 * <p>角色与权限查询链路：sys_user_role → sys_role（角色编码）、
 * sys_role_permission → sys_permission（权限编码）。</p>
 */
@Service
public class SysUserServiceImpl implements SysUserService {

    @Resource
    private SysUserMapper userMapper;

    @Resource
    private SysDeptMapper deptMapper;

    @Resource
    private SysUserRoleMapper userRoleMapper;

    @Resource
    private SysRoleMapper roleMapper;

    @Resource
    private SysRolePermissionMapper rolePermissionMapper;

    @Resource
    private SysPermissionMapper permissionMapper;

    @Override
    public LoginUser loadLoginUser(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            return null;
        }

        List<String> roles = new ArrayList<>();
        Set<String> permissions = new LinkedHashSet<>();

        List<SysUserRole> userRoles = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getUserId, userId));

        if (!userRoles.isEmpty()) {
            List<Long> roleIds = userRoles.stream().map(SysUserRole::getRoleId).toList();

            List<SysRole> sysRoles = roleMapper.selectBatchIds(roleIds);
            roles = sysRoles.stream().map(SysRole::getRoleCode).toList();

            List<SysRolePermission> rolePermissions = rolePermissionMapper.selectList(
                    new LambdaQueryWrapper<SysRolePermission>().in(SysRolePermission::getRoleId, roleIds));
            if (!rolePermissions.isEmpty()) {
                List<Long> permissionIds = rolePermissions.stream()
                        .map(SysRolePermission::getPermissionId)
                        .distinct()
                        .toList();
                List<SysPermission> sysPermissions = permissionMapper.selectBatchIds(permissionIds);
                sysPermissions.forEach(p -> permissions.add(p.getPermissionCode()));
            }
        }

        LoginUser loginUser = new LoginUser();
        loginUser.setId(user.getId());
        loginUser.setUsername(user.getUsername());
        loginUser.setRealName(user.getRealName());
        loginUser.setDeptId(user.getDeptId());
        loginUser.setRoles(roles);
        loginUser.setPermissions(permissions);
        return loginUser;
    }

    @Override
    public UserInfoVO getUserInfo() {
        LoginUser loginUser = SecurityUtils.requireLogin();

        UserInfoVO vo = new UserInfoVO();
        vo.setUserId(loginUser.getId());
        vo.setUsername(loginUser.getUsername());
        vo.setRealName(loginUser.getRealName());
        vo.setDeptId(loginUser.getDeptId());
        vo.setRoles(loginUser.getRoles());
        vo.setPermissions(new ArrayList<>(loginUser.getPermissions()));

        if (loginUser.getDeptId() != null) {
            SysDept dept = deptMapper.selectById(loginUser.getDeptId());
            if (dept != null) {
                vo.setDeptName(dept.getDeptName());
            }
        }
        return vo;
    }
}
