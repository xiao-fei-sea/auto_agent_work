package com.office.ai.tool;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.office.ai.llm.LlmToolDefinition;
import com.office.common.exception.BusinessException;
import com.office.common.result.ResultCode;

import jakarta.annotation.Resource;

/**
 * 工具注册表（W3.3.1）。
 *
 * <p>启动时扫描所有 {@link ToolProvider} 的 {@link OfficeTool} 方法；
 * 调用时按「Agent 分组 + 权限点 + 可信身份」三重校验，防止模型越权。</p>
 */
@Component
public class ToolRegistry {

    private static final Logger log = LoggerFactory.getLogger(ToolRegistry.class);

    /** 身份类参数禁止出现在工具签名中，必须从 ToolContext 获取 */
    private static final Set<String> FORBIDDEN_PARAMETERS =
            Set.of("userid", "user_id", "deptid", "dept_id", "roles", "permissions", "operatorid");

    /** Agent 类型 → 允许的工具分组（W3.3.1 分组授权） */
    private static final Map<String, Set<String>> AGENT_GROUPS = Map.of(
            "TASK", Set.of("TASK"),
            "CALENDAR", Set.of("CALENDAR"),
            "FILE", Set.of("FILE"),
            "NOTIFICATION", Set.of("NOTIFICATION", "EMPLOYEE"),
            "REVIEWER", Set.of("TASK", "CALENDAR", "FILE"),
            "PLANNER", Set.of("EMPLOYEE", "QUERY"),
            "CHAT", Set.of("TASK", "CALENDAR", "FILE", "EMPLOYEE", "NOTIFICATION", "APPROVAL")
    );

    private final Map<String, RegisteredTool> tools = new LinkedHashMap<>();

    @Resource
    private ToolCallRecorder toolCallRecorder;

    public ToolRegistry(List<ToolProvider> providers) {
        for (ToolProvider provider : providers) {
            register(provider);
        }
        log.info("工具注册完成，共 {} 个：{}", tools.size(), tools.keySet());
    }

    private void register(ToolProvider provider) {
        for (Method method : provider.getClass().getMethods()) {
            OfficeTool annotation = method.getAnnotation(OfficeTool.class);
            if (annotation == null) {
                continue;
            }
            if (tools.containsKey(annotation.name())) {
                throw new IllegalStateException("工具名称重复：" + annotation.name());
            }
            RegisteredTool tool = new RegisteredTool(annotation.name(), annotation.description(),
                    annotation.group(), annotation.permission(), annotation.sensitive(),
                    annotation.confirmType(), provider, method);

            Parameter[] parameters = method.getParameters();
            for (int index = 0; index < parameters.length; index++) {
                ToolParam param = parameters[index].getAnnotation(ToolParam.class);
                // ToolContext 由框架内部注入，不暴露给模型
                if (param == null && parameters[index].getType() == ToolContext.class) {
                    tool.getParameters().add(new RegisteredTool.ParameterDefinition(null, null,
                            false, ToolContext.class, parameters[index], index, false));
                    continue;
                }
                if (param == null) {
                    throw new IllegalStateException("工具 " + annotation.name() + " 的参数缺少 @ToolParam："
                            + parameters[index].getName());
                }
                if (FORBIDDEN_PARAMETERS.contains(param.value().toLowerCase())) {
                    throw new IllegalStateException("工具 " + annotation.name()
                            + " 禁止声明身份类参数：" + param.value());
                }
                tool.getParameters().add(new RegisteredTool.ParameterDefinition(param.value(),
                        param.description(), param.required(), parameters[index].getType(),
                        parameters[index], index, true));
            }
            tools.put(annotation.name(), tool);
        }
    }

    /** 按 Agent 类型返回可用工具定义（供模型 Function Calling 使用） */
    public List<LlmToolDefinition> definitions(String agentType) {
        Set<String> groups = allowedGroups(agentType);
        List<LlmToolDefinition> definitions = new ArrayList<>();
        for (RegisteredTool tool : tools.values()) {
            if (groups.contains(tool.getGroup())) {
                definitions.add(tool.definition());
            }
        }
        return definitions;
    }

    /** 工具是否存在 */
    public boolean contains(String name) {
        return tools.containsKey(name);
    }

    public RegisteredTool require(String name) {
        RegisteredTool tool = tools.get(name);
        if (tool == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "工具不存在：" + name);
        }
        return tool;
    }

    /**
     * 执行工具：分组授权 → 权限点校验 → 参数绑定 → 调用 → 记录日志。
     */
    public Map<String, Object> execute(String agentType, ToolContext context,
                                       String toolName, Map<String, Object> args) {
        RegisteredTool tool = require(toolName);
        if (!allowedGroups(agentType).contains(tool.getGroup())) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                    "Agent[" + agentType + "] 无权调用工具：" + toolName);
        }
        if (StringUtils.hasText(tool.getPermission())) {
            Set<String> permissions = context.getPermissions();
            if (permissions == null || !permissions.contains(tool.getPermission())) {
                throw new BusinessException(ResultCode.FORBIDDEN,
                        "缺少工具权限：" + tool.getPermission());
            }
        }

        Object[] methodArgs = bindArguments(tool, args == null ? Map.of() : args, context);
        long start = System.currentTimeMillis();
        try {
            Object result = tool.getMethod().invoke(tool.getBean(), methodArgs);
            long duration = System.currentTimeMillis() - start;
            Map<String, Object> payload = normalize(result);
            toolCallRecorder.record(context, toolName, args, payload,
                    "SUCCESS", duration, null);
            return payload;
        } catch (InvocationTargetException e) {
            long duration = System.currentTimeMillis() - start;
            Throwable cause = e.getTargetException();
            String message = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
            toolCallRecorder.record(context, toolName, args, null, "FAILED", duration, message);
            if (cause instanceof BusinessException businessException) {
                throw businessException;
            }
            throw new BusinessException(ResultCode.SERVER_ERROR, "工具执行失败：" + message);
        } catch (IllegalAccessException e) {
            throw new BusinessException(ResultCode.SERVER_ERROR, "工具调用异常：" + e.getMessage());
        }
    }

    private Object[] bindArguments(RegisteredTool tool, Map<String, Object> args, ToolContext context) {
        Object[] values = new Object[tool.getParameters().size()];
        for (RegisteredTool.ParameterDefinition definition : tool.getParameters()) {
            if (!definition.isExposed()) {
                values[definition.getIndex()] = context;
                continue;
            }
            Object value = args.get(definition.getName());
            if (value == null && definition.isRequired()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "缺少必填参数：" + definition.getName());
            }
            values[definition.getIndex()] = convert(value, definition.getType(), definition.getName());
        }
        return values;
    }

    private Object convert(Object value, Class<?> type, String name) {
        if (value == null) {
            return null;
        }
        if (type.isInstance(value)) {
            return value;
        }
        try {
            if (type == String.class) {
                return String.valueOf(value);
            }
            if (type == Long.class || type == long.class) {
                return Long.valueOf(String.valueOf(value).trim());
            }
            if (type == Integer.class || type == int.class) {
                return Integer.valueOf(String.valueOf(value).trim());
            }
            if (type == Double.class || type == double.class) {
                return Double.valueOf(String.valueOf(value).trim());
            }
            if (type == Boolean.class || type == boolean.class) {
                return Boolean.valueOf(String.valueOf(value).trim());
            }
            return com.office.ai.support.JsonUtils.mapper().convertValue(value, type);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                    "参数类型错误：" + name + " 应为 " + type.getSimpleName());
        }
    }

    private Map<String, Object> normalize(Object result) {
        if (result == null) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("success", true);
            return empty;
        }
        if (result instanceof Map<?, ?> map) {
            Map<String, Object> payload = new LinkedHashMap<>();
            map.forEach((key, value) -> payload.put(String.valueOf(key), value));
            return payload;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("success", true);
        payload.put("result", result);
        return payload;
    }

    private Set<String> allowedGroups(String agentType) {
        if (agentType == null) {
            return Set.of();
        }
        return AGENT_GROUPS.getOrDefault(agentType, Set.of());
    }

    /** 查询工具是否敏感（W5.5.2） */
    public boolean isSensitive(String toolName) {
        RegisteredTool tool = tools.get(toolName);
        return tool != null && tool.isSensitive();
    }

    /** 查询工具的分组（工具名集合，供计划校验） */
    public Set<String> toolNames() {
        return new LinkedHashSet<>(tools.keySet());
    }
}
