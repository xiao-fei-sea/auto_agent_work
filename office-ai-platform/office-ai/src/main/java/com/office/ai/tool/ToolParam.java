package com.office.ai.tool;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 工具参数注解（W3.3.1）：用于生成 JSON Schema 与参数绑定。
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface ToolParam {

    /** 参数名（模型可见） */
    String value();

    /** 参数说明 */
    String description() default "";

    /** 是否必填 */
    boolean required() default false;
}
