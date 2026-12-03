package com.office.ai.tool;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 工具方法注册注解（W3.3.1）。
 *
 * <p>标注在 {@link ToolProvider} 实现类的方法上，启动时由 {@link ToolRegistry}
 * 统一注册为 Function Calling 工具，并按 {@link #group()} 做 Agent 分组授权。</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OfficeTool {

    /** 工具名称（模型可见，全局唯一） */
    String name();

    /** 工具说明（模型可见，需明确用途与参数含义） */
    String description();

    /** 工具分组：TASK / CALENDAR / FILE / EMPLOYEE / NOTIFICATION / APPROVAL */
    String group();

    /** 调用所需权限点，空表示登录即可 */
    String permission() default "";

    /** 是否敏感操作（W5.5.2：需人工确认） */
    boolean sensitive() default false;

    /** 敏感操作确认类型：SEND_NOTIFICATION / DELETE_FILE / CANCEL_SCHEDULE */
    String confirmType() default "";
}
