package com.office.ai.tool;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.system.entity.SysDept;
import com.office.system.entity.SysUser;
import com.office.system.mapper.SysDeptMapper;
import com.office.system.mapper.SysUserMapper;

import jakarta.annotation.Resource;

/**
 * 员工姓名解析（W3.3）。
 *
 * <p>模型只能给出姓名，由后端解析为真实用户 ID，避免模型编造 ID；
 * 重名时拒绝并返回候选，要求用户补充信息。</p>
 */
@Component
public class EmployeeResolver {

    @Resource
    private SysUserMapper userMapper;

    @Resource
    private SysDeptMapper deptMapper;

    /**
     * 按姓名/用户名解析用户；为空时返回当前登录用户。
     */
    public SysUser resolve(Long userId, String name) {
        if (!StringUtils.hasText(name)) {
            SysUser self = userMapper.selectById(userId);
            if (self == null) {
                throw new BusinessException(ResultCode.NOT_FOUND, "当前用户不存在");
            }
            return self;
        }
        String keyword = name.trim();
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .and(wrapper -> wrapper.eq(SysUser::getRealName, keyword)
                        .or().eq(SysUser::getUsername, keyword))
                .eq(SysUser::getStatus, 1)
                .last("LIMIT 5"));
        if (users.isEmpty()) {
            List<SysUser> fuzzy = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                    .like(SysUser::getRealName, keyword)
                    .eq(SysUser::getStatus, 1)
                    .last("LIMIT 5"));
            if (fuzzy.isEmpty()) {
                throw new BusinessException(ResultCode.NOT_FOUND, "未找到员工：" + keyword);
            }
            if (fuzzy.size() > 1) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "员工姓名不唯一，请补充完整姓名：" + fuzzy.stream()
                                .map(SysUser::getRealName).toList());
            }
            return fuzzy.get(0);
        }
        if (users.size() > 1) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "员工姓名不唯一，请补充完整姓名：" + users.stream()
                            .map(SysUser::getRealName).toList());
        }
        return users.get(0);
    }

    /**
     * 批量解析姓名，忽略空项。
     */
    public List<Long> resolveIds(Long userId, List<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        return names.stream()
                .filter(StringUtils::hasText)
                .map(name -> resolve(null, name).getId())
                .distinct()
                .toList();
    }

    /** 部门名称 */
    public String deptName(Long deptId) {
        if (deptId == null) {
            return null;
        }
        SysDept dept = deptMapper.selectById(deptId);
        return dept == null ? null : dept.getDeptName();
    }

    /**
     * 按姓名/用户名模糊搜索员工（供 searchEmployee 工具使用）。
     */
    public List<SysUser> search(String keyword, int limit) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getStatus, 1);
        if (StringUtils.hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(SysUser::getRealName, value)
                    .or().like(SysUser::getUsername, value));
        }
        wrapper.orderByAsc(SysUser::getId).last("LIMIT " + Math.max(1, Math.min(limit, 20)));
        return userMapper.selectList(wrapper);
    }
}
