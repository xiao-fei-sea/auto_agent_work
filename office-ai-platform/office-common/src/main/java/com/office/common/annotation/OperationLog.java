package com.office.common.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解（W7.1.3）。
 *
 * <p>标注在业务服务方法上，由 {@code office-admin} 的切面异步记录操作人、模块、
 * 操作描述、请求信息、脱敏参数与耗时；日志写入失败不影响主流程。</p>
 *
 * <p>注解声明在公共模块，保证任务、审批、Agent、系统管理等各模块都能直接标注，
 * 而不需要反向依赖管理模块。</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OperationLog {

    /**
     * 操作模块，如"任务管理"。
     */
    String module();

    /**
     * 操作描述，如"创建任务"。
     */
    String operation();
}
