package com.office.system.service.impl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.office.common.annotation.OperationLog;
import com.office.common.exception.BusinessException;
import com.office.common.result.PageResult;
import com.office.common.result.ResultCode;
import com.office.system.dto.RoleDTO;
import com.office.system.dto.RoleQueryDTO;
import com.office.system.entity.SysPermission;
import com.office.system.entity.SysRole;
import com.office.system.entity.SysRolePermission;
import com.office.system.entity.SysUserRole;
import com.office.system.mapper.SysPermissionMapper;
import com.office.system.mapper.SysRoleMapper;
import com.office.system.mapper.SysRolePermissionMapper;
import com.office.system.mapper.SysUserRoleMapper;
import com.office.system.service.SysRoleService;
import com.office.system.vo.PermissionTreeVO;
import com.office.system.vo.RoleVO;

import jakarta.annotation.Resource;

/**
 * 角色权限服务实现（W2.1.6）。
 *
 * <p>授权变更后，已登录用户需重新认证（重新登录或刷新用户信息）才能生效，
 * 因权限点集合在每次请求时由 JWT 过滤器按最新角色权限重新加载。</p>
 */
@Service
public class SysRoleServiceImpl implements SysRoleService {

    /** 内置超级管理员角色编码，禁止删除 */
    private static final String SUPER_ADMIN_ROLE_CODE = "SUPER_ADMIN";

    private static final long MAX_PAGE_SIZE = 100L;

    @Resource
    private SysRoleMapper roleMapper;

    @Resource
    private SysPermissionMapper permissionMapper;

    @Resource
    private SysRolePermissionMapper rolePermissionMapper;

    @Resource
    private SysUserRoleMapper userRoleMapper;

    @Override
    public PageResult<RoleVO> page(RoleQueryDTO query) {
        long pageNum = query.getPageNum() == null || query.getPageNum() < 1 ? 1L : query.getPageNum();
        long pageSize = query.getPageSize() == null || query.getPageSize() < 1
                ? 10L : Math.min(query.getPageSize(), MAX_PAGE_SIZE);

        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getRoleName())) {
            wrapper.like(SysRole::getRoleName, query.getRoleName().trim());
        }
        if (StringUtils.hasText(query.getRoleCode())) {
            wrapper.like(SysRole::getRoleCode, query.getRoleCode().trim().toUpperCase());
        }
        wrapper.orderByAsc(SysRole::getId);

        Page<SysRole> page = roleMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<RoleVO> list = page.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(page.getTotal(), pageNum, pageSize, list);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "角色管理", operation = "新增角色")
    public void create(RoleDTO dto) {
        checkRoleCode(null, dto.getRoleCode());

        SysRole role = new SysRole();
        role.setRoleName(dto.getRoleName().trim());
        role.setRoleCode(dto.getRoleCode().trim().toUpperCase());
        role.setDescription(dto.getDescription());
        roleMapper.insert(role);

        if (dto.getPermissionIds() != null) {
            replacePermissions(role.getId(), dto.getPermissionIds());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "角色管理", operation = "修改角色")
    public void update(RoleDTO dto) {
        if (dto.getId() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "角色 ID 不能为空");
        }
        SysRole role = roleMapper.selectById(dto.getId());
        if (role == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");
        }

        String roleCode = dto.getRoleCode().trim().toUpperCase();
        if (SUPER_ADMIN_ROLE_CODE.equals(role.getRoleCode()) && !SUPER_ADMIN_ROLE_CODE.equals(roleCode)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "超级管理员角色编码不可修改");
        }
        checkRoleCode(dto.getId(), roleCode);

        role.setRoleName(dto.getRoleName().trim());
        role.setRoleCode(roleCode);
        role.setDescription(dto.getDescription());
        roleMapper.updateById(role);

        if (dto.getPermissionIds() != null) {
            replacePermissions(role.getId(), dto.getPermissionIds());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @OperationLog(module = "角色管理", operation = "删除角色")
    public void delete(Long roleId) {
        if (roleId == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "角色 ID 不能为空");
        }
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");
        }
        if (SUPER_ADMIN_ROLE_CODE.equals(role.getRoleCode())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "超级管理员角色不可删除");
        }

        Long bound = userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getRoleId, roleId));
        if (bound != null && bound > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该角色已分配给用户，无法删除");
        }

        roleMapper.deleteById(roleId);
        rolePermissionMapper.deleteByRoleIdPhysically(roleId);
    }

    @Override
    public List<PermissionTreeVO> permissionTree() {
        List<SysPermission> permissions = permissionMapper.selectList(new LambdaQueryWrapper<SysPermission>()
                .orderByAsc(SysPermission::getParentId)
                .orderByAsc(SysPermission::getId));

        Map<Long, PermissionTreeVO> nodeMap = new LinkedHashMap<>();
        for (SysPermission permission : permissions) {
            nodeMap.put(permission.getId(), toTreeVO(permission));
        }

        List<PermissionTreeVO> roots = new ArrayList<>();
        for (SysPermission permission : permissions) {
            PermissionTreeVO node = nodeMap.get(permission.getId());
            PermissionTreeVO parent = permission.getParentId() == null
                    ? null : nodeMap.get(permission.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        return roots;
    }

    @Override
    public List<Long> permissionIdsOf(Long roleId) {
        if (roleId == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "角色 ID 不能为空");
        }
        if (roleMapper.selectById(roleId) == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");
        }
        return rolePermissionMapper.selectList(new LambdaQueryWrapper<SysRolePermission>()
                        .eq(SysRolePermission::getRoleId, roleId))
                .stream()
                .map(SysRolePermission::getPermissionId)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignPermissions(Long roleId, List<Long> permissionIds) {
        if (roleId == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "角色 ID 不能为空");
        }
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在");
        }
        if (SUPER_ADMIN_ROLE_CODE.equals(role.getRoleCode())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "超级管理员角色拥有全部权限，无需分配");
        }
        replacePermissions(roleId, permissionIds);
    }

    /** 全量覆盖角色的权限点：物理删除旧关联后按有效 ID 重新写入 */
    private void replacePermissions(Long roleId, List<Long> permissionIds) {
        rolePermissionMapper.deleteByRoleIdPhysically(roleId);
        if (permissionIds == null || permissionIds.isEmpty()) {
            return;
        }
        List<Long> validIds = permissionMapper.selectBatchIds(permissionIds.stream().distinct().toList())
                .stream()
                .map(SysPermission::getId)
                .toList();
        for (Long permissionId : validIds) {
            SysRolePermission link = new SysRolePermission();
            link.setRoleId(roleId);
            link.setPermissionId(permissionId);
            rolePermissionMapper.insert(link);
        }
    }

    private void checkRoleCode(Long excludeId, String roleCode) {
        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleCode, roleCode.trim().toUpperCase());
        if (excludeId != null) {
            wrapper.ne(SysRole::getId, excludeId);
        }
        Long count = roleMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "角色编码已存在");
        }
    }

    private RoleVO toVO(SysRole role) {
        RoleVO vo = new RoleVO();
        vo.setId(role.getId());
        vo.setRoleName(role.getRoleName());
        vo.setRoleCode(role.getRoleCode());
        vo.setDescription(role.getDescription());
        vo.setCreateTime(role.getCreateTime());
        return vo;
    }

    private PermissionTreeVO toTreeVO(SysPermission permission) {
        PermissionTreeVO vo = new PermissionTreeVO();
        vo.setId(permission.getId());
        vo.setPermissionName(permission.getPermissionName());
        vo.setPermissionCode(permission.getPermissionCode());
        vo.setParentId(permission.getParentId());
        vo.setPermissionType(permission.getPermissionType());
        return vo;
    }
}
