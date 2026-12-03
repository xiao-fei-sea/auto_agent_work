package com.office.ai.tool;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.util.StringUtils;

import com.office.ai.llm.LlmToolDefinition;

import lombok.Getter;

/**
 * 已注册的工具（W3.3.1）。
 */
@Getter
public class RegisteredTool {

    private final String name;

    private final String description;

    private final String group;

    private final String permission;

    private final boolean sensitive;

    private final String confirmType;

    private final Object bean;

    private final Method method;

    /** 参数定义，顺序与方法签名一致 */
    private final List<ParameterDefinition> parameters = new ArrayList<>();

    public RegisteredTool(String name, String description, String group, String permission,
                          boolean sensitive, String confirmType, Object bean, Method method) {
        this.name = name;
        this.description = description;
        this.group = group;
        this.permission = permission;
        this.sensitive = sensitive;
        this.confirmType = confirmType;
        this.bean = bean;
        this.method = method;
        this.method.setAccessible(true);
    }

    /** 生成给模型看的工具定义 */
    public LlmToolDefinition definition() {
        LlmToolDefinition definition = new LlmToolDefinition();
        definition.setName(name);
        definition.setDescription(description);

        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        for (ParameterDefinition parameter : parameters) {
            if (!parameter.isExposed()) {
                continue;
            }
            Map<String, Object> schema = new LinkedHashMap<>();
            schema.put("type", jsonType(parameter.getType()));
            if (StringUtils.hasText(parameter.getDescription())) {
                schema.put("description", parameter.getDescription());
            }
            properties.put(parameter.getName(), schema);
            if (parameter.isRequired()) {
                required.add(parameter.getName());
            }
        }
        Map<String, Object> parametersSchema = new LinkedHashMap<>();
        parametersSchema.put("type", "object");
        parametersSchema.put("properties", properties);
        parametersSchema.put("required", required);
        definition.setParameters(parametersSchema);
        return definition;
    }

    /** 单个参数定义 */
    @Getter
    public static class ParameterDefinition {

        private final String name;

        private final String description;

        private final boolean required;

        private final Class<?> type;

        private final Parameter parameter;

        /** 参数在方法签名中的位置 */
        private final int index;

        /** 是否暴露给模型；ToolContext 为内部注入参数，不进入 JSON Schema */
        private final boolean exposed;

        public ParameterDefinition(String name, String description, boolean required,
                                   Class<?> type, Parameter parameter, int index, boolean exposed) {
            this.name = name;
            this.description = description;
            this.required = required;
            this.type = type;
            this.parameter = parameter;
            this.index = index;
            this.exposed = exposed;
        }
    }

    private String jsonType(Class<?> type) {
        if (type == Long.class || type == long.class
                || type == Integer.class || type == int.class) {
            return "integer";
        }
        if (type == Double.class || type == double.class
                || type == Float.class || type == float.class) {
            return "number";
        }
        if (type == Boolean.class || type == boolean.class) {
            return "boolean";
        }
        if (List.class.isAssignableFrom(type)) {
            return "array";
        }
        return "string";
    }
}
