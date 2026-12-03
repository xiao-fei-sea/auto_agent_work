package com.office.workflow.config;

import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.spring.boot.EngineConfigurationConfigurer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Flowable 引擎配置（W6.1.1）。
 *
 * <p>审批场景为同步流转，关闭异步执行器避免额外的作业线程与 ACT_RU_JOB 轮询；
 * 其余能力（流程定义自动部署、历史记录）沿用 Starter 默认配置。
 * 数据库建表由 {@code flowable.database-schema-update=true} 控制。</p>
 */
@Configuration
public class FlowableConfig implements EngineConfigurationConfigurer<SpringProcessEngineConfiguration> {

    private static final Logger log = LoggerFactory.getLogger(FlowableConfig.class);

    @Override
    public void configure(SpringProcessEngineConfiguration configuration) {
        configuration.setAsyncExecutorActivate(false);
        log.info("Flowable 引擎配置完成：异步执行器已关闭，流程定义自动扫描 classpath*:/processes/");
    }

    /**
     * Flowable Starter 需要名为 {@code applicationTaskExecutor} 的异步执行器。
     *
     * <p>项目内已自定义多个 {@link ThreadPoolTaskExecutor}，Spring Boot 默认的
     * {@code applicationTaskExecutor} 因「存在自定义 Executor」而退让，因此在此显式提供，
     * 避免流程引擎启动失败。</p>
     */
    @Bean(name = "applicationTaskExecutor")
    public AsyncTaskExecutor applicationTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("flowable-async-");
        executor.initialize();
        return executor;
    }
}
