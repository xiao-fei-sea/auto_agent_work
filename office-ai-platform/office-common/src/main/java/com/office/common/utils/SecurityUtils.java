package com.office.common.utils;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;

/**
 * 可信用户上下文工具。
 *
 * <p>从 {@code SecurityContextHolder} 读取当前登录用户，
 * 身份信息只能来自后端认证上下文，不能来自模型输出或前端入参。</p>
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    /**
     * 获取当前登录用户，未登录返回 null。
     */
    public static LoginUser getLoginUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser loginUser) {
            return loginUser;
        }
        return null;
    }

    /**
     * 获取当前登录用户，未登录抛出 401 业务异常。
     */
    public static LoginUser requireLogin() {
        LoginUser loginUser = getLoginUser();
        if (loginUser == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        return loginUser;
    }

    /**
     * 获取当前登录用户 ID，未登录抛出 401。
     */
    public static Long getUserId() {
        return requireLogin().getId();
    }

    /**
     * 获取当前登录用户名，未登录抛出 401。
     */
    public static String getUsername() {
        return requireLogin().getUsername();
    }

    /**
     * 校验当前用户是否拥有指定权限点。
     */
    public static boolean hasPermission(String permission) {
        LoginUser loginUser = getLoginUser();
        return loginUser != null
                && loginUser.getPermissions() != null
                && loginUser.getPermissions().contains(permission);
    }
}
