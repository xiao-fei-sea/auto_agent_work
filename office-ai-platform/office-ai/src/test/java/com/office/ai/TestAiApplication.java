package com.office.ai;

import org.springframework.boot.SpringBootConfiguration;

/**
 * MockMvc 切片测试用的最小启动配置（W7.2.3）。
 *
 * <p>office-ai 模块没有启动类，{@code @WebMvcTest} 需要一个
 * {@code @SpringBootConfiguration} 作为上下文入口。本类不扫描任何组件、
 * 不开启自动配置，真正装配的 Controller 与切面由测试类上的
 * {@code @ContextConfiguration} 显式指定，避免引入数据库、消息队列等重依赖。</p>
 */
@SpringBootConfiguration
public class TestAiApplication {
}
