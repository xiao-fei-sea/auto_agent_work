package com.office.common.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.office.common.utils.SecurityUtils;

/**
 * 数据权限基类（W1.3.6）：按部门过滤的查询条件封装。
 *
 * <p>供任务、日程等模块复用：超管不过滤，其余按登录人部门过滤；
 * 登录人无部门时条件置为 -1，保证查不到任何数据（fail-safe，防止越权）。</p>
 */
public final class DataScopeHelper {

    /** 超级管理员角色编码（与 deploy/sql/init.sql 初始数据一致） */
    public static final String ROLE_SUPER_ADMIN = "SUPER_ADMIN";

    private DataScopeHelper() {
    }

    /**
     * 当前登录人是否为超级管理员。
     */
    public static boolean isSuperAdmin() {
        LoginUser user = SecurityUtils.requireLogin();
        return user.getRoles() != null && user.getRoles().contains(ROLE_SUPER_ADMIN);
    }

    /**
     * 追加部门过滤条件：超管跳过，其余 {@code dept_id = 登录人部门}。
     *
     * @param wrapper      已有条件的工作流包装器
     * @param deptIdColumn 实体上的部门字段引用，如 TaskInfo::getDeptId
     * @return 同一个 wrapper，便于链式调用
     */
    public static <T> LambdaQueryWrapper<T> applyDeptScope(LambdaQueryWrapper<T> wrapper,
            SFunction<T, ?> deptIdColumn) {
        if (isSuperAdmin()) {
            return wrapper;
        }
        Long deptId = SecurityUtils.requireLogin().getDeptId();
        wrapper.eq(deptIdColumn, deptId != null ? deptId : -1L);
        return wrapper;
    }
}
