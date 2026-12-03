package com.office.ai.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import com.office.ai.TestAiApplication;
import com.office.ai.service.AgentChatService;
import com.office.ai.service.AgentExecutionService;
import com.office.common.exception.BusinessException;
import com.office.common.exception.GlobalExceptionHandler;
import com.office.common.result.ResultCode;
import com.office.common.security.LoginUser;

/**
 * Agent 接口 MockMvc 切片测试（W7.2.3）。
 *
 * <p>覆盖参数校验、未登录 401、执行详情不存在 404、非本人访问 403、
 * 计划校验失败 2001 五类边界；业务服务使用 Mock 替代，
 * 只验证 Controller 与全局异常处理的行为，不依赖数据库与模型服务。</p>
 */
@WebMvcTest(controllers = {AgentChatController.class, AgentExecutionController.class})
@ContextConfiguration(classes = {
        TestAiApplication.class,
        AgentChatController.class,
        AgentExecutionController.class,
        GlobalExceptionHandler.class,
        AgentApiMockMvcTest.TestSecurityConfig.class
})
class AgentApiMockMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AgentChatService chatService;

    @MockBean
    private AgentExecutionService executionService;

    private Authentication loginAs(Long userId, String username) {
        LoginUser user = new LoginUser();
        user.setId(userId);
        user.setUsername(username);
        user.setRoles(List.of("EMPLOYEE"));
        user.setPermissions(Set.of("agent:execute", "agent:confirm", "agent:cancel"));
        return new UsernamePasswordAuthenticationToken(user, null, List.of());
    }

    @Test
    @DisplayName("对话消息为空时返回 400 参数校验失败")
    void chatWithBlankMessageReturns400() throws Exception {
        mockMvc.perform(post("/api/agent/chat")
                        .with(authentication(loginAs(1L, "admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("消息内容不能为空"));
    }

    @Test
    @DisplayName("未登录提交执行返回 401")
    void executeWithoutTokenReturns401() throws Exception {
        mockMvc.perform(post("/api/agent/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userRequest\":\"帮我创建任务\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("需求为空时提交执行返回 400")
    void executeWithBlankRequestReturns400() throws Exception {
        mockMvc.perform(post("/api/agent/execute")
                        .with(authentication(loginAs(1L, "admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userRequest\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("执行记录不存在时返回业务码 404")
    void detailNotFoundReturns404() throws Exception {
        when(executionService.detail(eq(999L)))
                .thenThrow(new BusinessException(ResultCode.NOT_FOUND, "执行记录不存在"));

        mockMvc.perform(get("/api/agent/execution/999")
                        .with(authentication(loginAs(2L, "zhangsan"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("执行记录不存在"));
    }

    @Test
    @DisplayName("查看他人执行记录返回业务码 403")
    void detailOfOtherUserReturns403() throws Exception {
        when(executionService.detail(eq(7L)))
                .thenThrow(new BusinessException(ResultCode.FORBIDDEN, "无权查看该执行记录"));

        mockMvc.perform(get("/api/agent/execution/7")
                        .with(authentication(loginAs(2L, "zhangsan"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("无权查看该执行记录"));
    }

    @Test
    @DisplayName("计划校验失败时返回业务码 2001")
    void executeWithInvalidPlanReturns2001() throws Exception {
        when(executionService.submit(any()))
                .thenThrow(new BusinessException(ResultCode.PLAN_INVALID, "步骤依赖形成循环"));

        mockMvc.perform(post("/api/agent/execute")
                        .with(authentication(loginAs(1L, "admin")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userRequest\":\"帮我创建任务并通知\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2001))
                .andExpect(jsonPath("$.message").value("步骤依赖形成循环"));
    }

    /**
     * 测试专用安全链：所有请求必须认证，未认证直接返回 401，
     * 与生产环境的「未登录 401」行为保持一致。
     */
    @org.springframework.boot.test.context.TestConfiguration
    @EnableWebSecurity
    static class TestSecurityConfig {

        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            http.csrf(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                    .exceptionHandling(entry -> entry.authenticationEntryPoint(
                            (request, response, exception) -> response.sendError(401)));
            return http.build();
        }
    }
}
