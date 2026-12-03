package com.office.ai.support;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import com.office.common.security.LoginUser;

/**
 * Agent 线程身份绑定（W3.3.2）。
 *
 * <p>异步执行线程没有 HTTP 请求携带的 SecurityContext，必须在执行步骤前
 * 用发起人身份显式绑定，执行结束后恢复原上下文，避免线程池串号。</p>
 */
public final class AgentSecurityContext {

    private AgentSecurityContext() {
    }

    /**
     * 以指定用户身份执行，执行完毕后恢复原上下文。
     */
    public static <T> T callAs(LoginUser loginUser, Supplier<T> action) {
        SecurityContext previous = SecurityContextHolder.getContext();
        try {
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(loginUser, null, List.of());
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            return action.get();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    /**
     * 以指定用户身份执行（无返回值）。
     */
    public static void runAs(LoginUser loginUser, Runnable action) {
        callAs(loginUser, () -> {
            action.run();
            return null;
        });
    }
}
