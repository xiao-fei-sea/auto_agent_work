package com.office.ai.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.office.ai.config.AiProperties;
import com.office.ai.tool.ToolContext;
import com.office.ai.tool.ToolRegistry;
import com.office.common.exception.BusinessException;
import com.office.common.exception.GlobalExceptionHandler;
import com.office.common.result.ResultCode;

/**
 * 内部工具回调端点单元测试（commit 6）。
 *
 * <p>独立 MockMvc（不加载 Spring 上下文）+ mock {@link ToolRegistry}，
 * 覆盖令牌缺失/错误拒绝、成功执行、身份上下文缺失、业务异常映射四类边界。</p>
 */
class InternalToolControllerTest {

    private static final String VALID_TOKEN = "unit-test-token";

    private MockMvc mockMvc;

    private ToolRegistry toolRegistry;

    @BeforeEach
    void setUp() {
        toolRegistry = mock(ToolRegistry.class);
        AiProperties properties = new AiProperties();
        properties.setInternalToken(VALID_TOKEN);

        InternalToolController controller = new InternalToolController();
        // @Resource 字段注入（独立 MockMvc 无 Spring 容器）
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "properties", properties);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "toolRegistry", toolRegistry);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private String validBody() {
        return "{\"agentType\":\"CHAT\",\"toolName\":\"createTask\","
                + "\"args\":{\"title\":\"评审\"},"
                + "\"context\":{\"userId\":1,\"username\":\"admin\","
                + "\"permissions\":[\"task:create\"],\"agentType\":\"CHAT\"}}";
    }

    @Test
    @DisplayName("令牌缺失时返回 401 业务码且不执行工具")
    void rejectsMissingToken() throws Exception {
        mockMvc.perform(post("/api/internal/agent/tools/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));

        verify(toolRegistry, never()).execute(anyString(), any(), anyString(), any());
    }

    @Test
    @DisplayName("令牌错误时返回 401 业务码且不执行工具")
    void rejectsWrongToken() throws Exception {
        mockMvc.perform(post("/api/internal/agent/tools/execute")
                        .header("X-Internal-Token", "wrong-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401));

        verify(toolRegistry, never()).execute(anyString(), any(), anyString(), any());
    }

    @Test
    @DisplayName("令牌正确时执行工具并返回 data")
    void executesWithValidToken() throws Exception {
        when(toolRegistry.execute(eq("CHAT"), any(ToolContext.class),
                eq("createTask"), any()))
                .thenReturn(Map.of("success", true, "taskId", 9));

        mockMvc.perform(post("/api/internal/agent/tools/execute")
                        .header("X-Internal-Token", VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.taskId").value(9));

        // 身份上下文从请求体反序列化后透传给 ToolRegistry（由其完成权限校验）
        verify(toolRegistry).execute(eq("CHAT"), any(ToolContext.class),
                eq("createTask"), any());
    }

    @Test
    @DisplayName("缺少可信身份上下文时返回 400 且不执行工具")
    void rejectsMissingContext() throws Exception {
        String body = "{\"agentType\":\"CHAT\",\"toolName\":\"createTask\",\"args\":{}}";

        mockMvc.perform(post("/api/internal/agent/tools/execute")
                        .header("X-Internal-Token", VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        verify(toolRegistry, never()).execute(anyString(), any(), anyString(), any());
    }

    @Test
    @DisplayName("工具执行抛业务异常时按 Result 信封返回对应错误码")
    void mapsBusinessExceptionToErrorCode() throws Exception {
        when(toolRegistry.execute(eq("CHAT"), any(ToolContext.class),
                eq("createTask"), any()))
                .thenThrow(new BusinessException(ResultCode.FORBIDDEN, "缺少工具权限：task:create"));

        mockMvc.perform(post("/api/internal/agent/tools/execute")
                        .header("X-Internal-Token", VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("缺少工具权限：task:create"));
    }

    @Test
    @DisplayName("权限点集合从身份上下文正确反序列化")
    void deserializesPermissionsFromContext() throws Exception {
        when(toolRegistry.execute(eq("CHAT"), any(ToolContext.class),
                eq("createTask"), any()))
                .thenReturn(Map.of("success", true));

        mockMvc.perform(post("/api/internal/agent/tools/execute")
                        .header("X-Internal-Token", VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        org.mockito.ArgumentCaptor<ToolContext> captor =
                org.mockito.ArgumentCaptor.forClass(ToolContext.class);
        verify(toolRegistry).execute(eq("CHAT"), captor.capture(),
                eq("createTask"), any());
        ToolContext context = captor.getValue();
        org.junit.jupiter.api.Assertions.assertEquals(1L, context.getUserId());
        org.junit.jupiter.api.Assertions.assertEquals(Set.of("task:create"), context.getPermissions());
    }
}
