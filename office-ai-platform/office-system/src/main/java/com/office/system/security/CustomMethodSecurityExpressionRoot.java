package com.office.system.security;

import org.springframework.security.access.expression.SecurityExpressionRoot;
import org.springframework.security.access.expression.method.MethodSecurityExpressionOperations;
import org.springframework.security.core.Authentication;

import com.office.common.utils.SecurityUtils;

/**
 * 自定义方法安全表达式根对象（W1.3.5）。
 *
 * <p>框架内置 {@code MethodSecurityExpressionRoot} 为包私有且 {@code hasAuthority}
 * 等方法为 final，无法扩展单参形式；本类继承公开的 {@link SecurityExpressionRoot}
 * 并实现 {@link MethodSecurityExpressionOperations}，新增
 * {@code hasPermission('task:create')} 单参重载，与《07-编码规范》一致。</p>
 */
public class CustomMethodSecurityExpressionRoot extends SecurityExpressionRoot
        implements MethodSecurityExpressionOperations {

    private Object filterObject;

    private Object returnObject;

    private Object target;

    public CustomMethodSecurityExpressionRoot(Authentication authentication) {
        super(authentication);
    }

    /**
     * 单参权限判定：读取 SecurityContext 中登录人的权限点集合。
     */
    public boolean hasPermission(String permission) {
        return SecurityUtils.hasPermission(permission);
    }

    @Override
    public void setFilterObject(Object filterObject) {
        this.filterObject = filterObject;
    }

    @Override
    public Object getFilterObject() {
        return filterObject;
    }

    @Override
    public void setReturnObject(Object returnObject) {
        this.returnObject = returnObject;
    }

    @Override
    public Object getReturnObject() {
        return returnObject;
    }

    @Override
    public Object getThis() {
        return target;
    }

    public void setThis(Object target) {
        this.target = target;
    }
}
