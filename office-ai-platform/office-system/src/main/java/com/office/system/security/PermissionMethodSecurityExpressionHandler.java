package com.office.system.security;

import java.lang.reflect.Method;
import java.util.function.Supplier;

import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.core.Authentication;

/**
 * 自定义方法安全表达式处理器（W1.3.5）。
 *
 * <p>覆写公开非 final 的 {@code createEvaluationContext(Supplier, MethodInvocation)}：
 * 根对象换成 {@link CustomMethodSecurityExpressionRoot}（支持单参 hasPermission），
 * 上下文改用公开的 {@link MethodBasedEvaluationContext}
 * （框架的 MethodSecurityEvaluationContext 为包私有不可复用）。
 * 通过暴露同类型 {@code @Bean} 由 {@code PrePostMethodSecurityConfiguration}
 * 自动替换默认处理器。</p>
 */
public class PermissionMethodSecurityExpressionHandler extends DefaultMethodSecurityExpressionHandler {

    @Override
    public EvaluationContext createEvaluationContext(Supplier<Authentication> authentication,
            MethodInvocation invocation) {

        CustomMethodSecurityExpressionRoot root = new CustomMethodSecurityExpressionRoot(authentication.get());
        root.setThis(invocation.getThis());
        root.setPermissionEvaluator(getPermissionEvaluator());
        root.setTrustResolver(getTrustResolver());
        root.setRoleHierarchy(getRoleHierarchy());
        root.setDefaultRolePrefix(getDefaultRolePrefix());

        Object target = invocation.getThis();
        Class<?> targetClass = target != null
                ? AopProxyUtils.ultimateTargetClass(target)
                : invocation.getMethod().getDeclaringClass();
        Method method = AopUtils.getMostSpecificMethod(invocation.getMethod(), targetClass);

        ParameterNameDiscoverer parameterNameDiscoverer = getParameterNameDiscoverer();
        MethodBasedEvaluationContext context = new MethodBasedEvaluationContext(
                root, method, invocation.getArguments(), parameterNameDiscoverer);
        context.setBeanResolver(getBeanResolver());
        return context;
    }
}
