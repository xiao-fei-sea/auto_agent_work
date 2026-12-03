package com.office.system.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.office.common.result.Result;
import com.office.common.result.ResultCode;
import com.office.common.utils.JwtUtils;
import com.office.system.service.SysUserService;

import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Spring Security 配置（W1.3.5）。
 *
 * <p>无状态 JWT 认证（禁用 Session/CSRF）；白名单外全部要求登录；
 * {@code @EnableMethodSecurity} 启用 {@code @PreAuthorize} 方法级授权，
 * 并注册自定义表达式处理器以支持单参 {@code hasPermission('task:create')}
 * （框架内置仅 2/3 参形式，见《07-编码规范》Controller 示例）。</p>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /** 匿名白名单：登录、注册、冒烟接口、Knife4j 文档、错误页 */
    public static final String[] WHITE_LIST = {
            "/api/auth/login",
            "/api/auth/register",
            "/api/hello",
            "/error",
            "/doc.html",
            "/webjars/**",
            "/v3/api-docs/**",
            "/favicon.ico"
    };

    @Resource
    private JwtUtils jwtUtils;

    @Resource
    private SysUserService userService;

    @Resource
    private ObjectMapper objectMapper;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        JwtAuthenticationFilter jwtFilter = new JwtAuthenticationFilter(jwtUtils, userService, objectMapper);

        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(WHITE_LIST).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint((req, resp, e) ->
                                writeJson(resp, HttpServletResponse.SC_UNAUTHORIZED, ResultCode.UNAUTHORIZED))
                        .accessDeniedHandler((req, resp, e) ->
                                writeJson(resp, HttpServletResponse.SC_FORBIDDEN, ResultCode.FORBIDDEN)))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public MethodSecurityExpressionHandler methodSecurityExpressionHandler() {
        return new PermissionMethodSecurityExpressionHandler();
    }

    private void writeJson(HttpServletResponse response, int status, ResultCode code) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(Result.error(code)));
    }
}
