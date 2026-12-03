package com.office.system.service.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.office.common.annotation.OperationLog;
import com.office.common.exception.BusinessException;
import com.office.common.result.PageResult;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;
import com.office.common.utils.SecurityUtils;
import com.office.system.dto.UserDTO;
import com.office.system.dto.UserQueryDTO;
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
import com.office.system.vo.UserVO;

import jakarta.annotation.Resource;

/**
 * 系统用户服务实现（W1.3.3 / W1.3.4 / W2.1.3）。
 *
 * <p>角色与权限查询链路：sys_user_role → sys_role（角色编码）、
 * sys_role_permission → sys_permission（权限编码）。</p>
 */
@Service
public class SysUserServiceImpl implements SysUserService {

    /** 超级管理员用户 ID，禁止删除/禁用，避免系统失去唯一管理入口 */
    private static final long SUPER_ADMIN_USER_ID = 1L;

    private static final long MAX_PAGE_SIZE = 100L;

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

    @Resource
    private PasswordEncoder passwordEncoder;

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

    @Override
    public PageResult<UserVO> page(UserQueryDTO query) {
        long pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1L : query.getPageNum();
        long pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 10L : Math.min(query.getPageSize(), MAX_PAGE_SIZE);

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getUsername())) {
            wrapper.like(SysUser::getUsername, query.getUsername().trim());
        }
        if (StringUtils.hasText(query.getRealName())) {
            wrapper.like(SysUser::getRealName, query.getRealName().trim());
        }
        if (query.getDeptId() != null) {
            wrapper.eq(SysUser::getDeptId, query.getDeptId());
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysUser::getStatus, query.getStatus());
        }
        wrapper.orderByDesc(SysUser::getId);

        Page<SysUser> page = userMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        return PageResult.of(page.getTotal(), pageNum, pageSize, toVOList(page.getRecords()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "用户管理", operation = "新增用户")
    public void create(UserDTO dto) {
        if (!StringUtils.hasText(dto.getPassword())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "密码不能为空");
        }
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, dto.getUsername()));
        if (exists != null && exists > 0) {
            throw new BusinessException(ResultCode.USER_EXISTS);
        }
        checkDept(dto.getDeptId());

        SysUser user = new SysUser();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRealName(StringUtils.hasText(dto.getRealName()) ? dto.getRealName().trim() : dto.getUsername());
        user.setPhone(emptyToNull(dto.getPhone()));
        user.setEmail(emptyToNull(dto.getEmail()));
        user.setDeptId(dto.getDeptId());
        user.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        userMapper.insert(user);

        bindRoles(user.getId(), dto.getRoleIds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "用户管理", operation = "修改用户")
    public void update(UserDTO dto) {
        if (dto.getId() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "用户 ID 不能为空");
        }
        SysUser user = userMapper.selectById(dto.getId());
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }

        if (!dto.getUsername().equals(user.getUsername())) {
            Long exists = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getUsername, dto.getUsername())
                    .ne(SysUser::getId, dto.getId()));
            if (exists != null && exists > 0) {
                throw new BusinessException(ResultCode.USER_EXISTS);
            }
            user.setUsername(dto.getUsername());
        }

        if (StringUtils.hasText(dto.getPassword())) {
            user.setPassword(passwordEncoder.encode(dto.getPassword()));
        }
        user.setRealName(StringUtils.hasText(dto.getRealName()) ? dto.getRealName().trim() : user.getUsername());
        user.setPhone(emptyToNull(dto.getPhone()));
        user.setEmail(emptyToNull(dto.getEmail()));
        if (dto.getDeptId() != null) {
            checkDept(dto.getDeptId());
            user.setDeptId(dto.getDeptId());
        }
        if (dto.getStatus() != null) {
            if (SUPER_ADMIN_USER_ID == user.getId() && dto.getStatus() != 1) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "超级管理员账号不可禁用");
            }
            user.setStatus(dto.getStatus());
        }
        userMapper.updateById(user);

        if (dto.getRoleIds() != null) {
            bindRoles(user.getId(), dto.getRoleIds());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "用户管理", operation = "删除用户")
    public void delete(Long id) {
        if (id == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "用户 ID 不能为空");
        }
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }
        if (SUPER_ADMIN_USER_ID == id) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "超级管理员账号不可删除");
        }
        LoginUser current = SecurityUtils.getLoginUser();
        if (current != null && id.equals(current.getId())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不能删除当前登录账号");
        }

        userMapper.deleteById(id);
        userRoleMapper.deleteByUserIdPhysically(id);
    }

    /** 重建角色绑定：先物理删除旧绑定，再按 ID 集合插入 */
    private void bindRoles(Long userId, List<Long> roleIds) {
        userRoleMapper.deleteByUserIdPhysically(userId);
        if (roleIds == null || roleIds.isEmpty()) {
            return;
        }
        List<Long> validRoleIds = roleMapper.selectBatchIds(roleIds.stream().distinct().toList())
                .stream()
                .map(SysRole::getId)
                .toList();
        for (Long roleId : validRoleIds) {
            SysUserRole link = new SysUserRole();
            link.setUserId(userId);
            link.setRoleId(roleId);
            userRoleMapper.insert(link);
        }
    }

    private void checkDept(Long deptId) {
        if (deptId != null && deptMapper.selectById(deptId) == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "所属部门不存在");
        }
    }

    private String emptyToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    /** 列表数据补齐部门名与角色（批量查询，避免 N+1） */
    private List<UserVO> toVOList(List<SysUser> users) {
        List<UserVO> list = new ArrayList<>();
        if (users.isEmpty()) {
            return list;
        }

        List<Long> userIds = users.stream().map(SysUser::getId).toList();

        Map<Long, String> deptNames = new HashMap<>();
        List<Long> deptIds = users.stream()
                .map(SysUser::getDeptId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (!deptIds.isEmpty()) {
            deptMapper.selectBatchIds(deptIds).forEach(d -> deptNames.put(d.getId(), d.getDeptName()));
        }

        Map<Long, List<SysRole>> rolesByUser = new HashMap<>();
        List<SysUserRole> links = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                .in(SysUserRole::getUserId, userIds));
        if (!links.isEmpty()) {
            List<Long> roleIds = links.stream().map(SysUserRole::getRoleId).distinct().toList();
            Map<Long, SysRole> roleMap = new HashMap<>();
            roleMapper.selectBatchIds(roleIds).forEach(r -> roleMap.put(r.getId(), r));
            for (SysUserRole link : links) {
                SysRole role = roleMap.get(link.getRoleId());
                if (role != null) {
                    rolesByUser.computeIfAbsent(link.getUserId(), k -> new ArrayList<>()).add(role);
                }
            }
        }

        for (SysUser user : users) {
            UserVO vo = new UserVO();
            vo.setId(user.getId());
            vo.setUsername(user.getUsername());
            vo.setRealName(user.getRealName());
            vo.setPhone(user.getPhone());
            vo.setEmail(user.getEmail());
            vo.setDeptId(user.getDeptId());
            vo.setDeptName(deptNames.get(user.getDeptId()));
            vo.setStatus(user.getStatus());
            vo.setCreateTime(user.getCreateTime());

            List<SysRole> roles = rolesByUser.getOrDefault(user.getId(), List.of());
            vo.setRoleIds(roles.stream().map(SysRole::getId).toList());
            vo.setRoleNames(roles.stream().map(SysRole::getRoleName).toList());
            list.add(vo);
        }
        return list;
    }
}
