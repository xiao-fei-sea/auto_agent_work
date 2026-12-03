package com.office.system.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.PathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.office.common.exception.BusinessException;
import com.office.common.result.Result;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;
import com.office.common.utils.JwtUtils;
import com.office.system.service.SysUserService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * JWT 认证过滤器（W1.3.3）。
 *
 * <p>职责：白名单路径直接放行；解析 {@code Authorization: Bearer <token>}，
 * 有效则查询用户角色权限组装 {@link LoginUser} 并写入 {@code SecurityContextHolder}，
 * 无效或过期返回 HTTP 401；未携带 Token 时保持匿名，交由授权规则决定。
 * 身份信息只来自 Token 解析 + 数据库查询，禁止来自入参（可信上下文铁律）。</p>
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    /** 允许通过查询参数传 Token 的 SSE 路径前缀（W6.2.1） */
    private static final String SSE_PATH_PREFIX = "/api/agent/stream/";

    private static final PathMatcher PATH_MATCHER = new AntPathMatcher();

    private final JwtUtils jwtUtils;

    private final SysUserService userService;

    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(JwtUtils jwtUtils, SysUserService userService, ObjectMapper objectMapper) {
        this.jwtUtils = jwtUtils;
        this.userService = userService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String path = request.getRequestURI();
        if (isWhitelisted(path)) {
            chain.doFilter(request, response);
            return;
        }

        String header = request.getHeader("Authorization");
        String token;
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            token = header.substring(BEARER_PREFIX.length());
        } else if (path.startsWith(SSE_PATH_PREFIX)) {
            // EventSource 无法设置请求头，仅 SSE 路径允许通过查询参数传 Token（W6.2.1）
            token = request.getParameter("token");
        } else {
            token = null;
        }
        if (token == null || token.isBlank()) {
            chain.doFilter(request, response);
            return;
        }

        try {
            if (!jwtUtils.validateToken(token)) {
                writeUnauthorized(response);
                return;
            }

            LoginUser loginUser = userService.loadLoginUser(jwtUtils.getUserId(token));
            if (loginUser == null) {
                writeUnauthorized(response);
                return;
            }

            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    loginUser, null,
                    loginUser.getPermissions().stream().map(SimpleGrantedAuthority::new).toList());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            chain.doFilter(request, response);
        } catch (BusinessException e) {
            writeUnauthorized(response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private boolean isWhitelisted(String path) {
        return Arrays.stream(SecurityConfig.WHITE_LIST).anyMatch(p -> PATH_MATCHER.match(p, path));
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(Result.error(ResultCode.UNAUTHORIZED)));
    }
}
