package com.office.ai.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Agent 执行线程池配置（W4.4.3）。
 *
 * <p>无依赖关系的步骤并行执行，线程池由 Coordinator 注入使用；
 * 有界队列防止突发请求耗尽系统资源。</p>
 */
@Configuration
public class AgentExecutorConfig {

    @Bean(name = "agentExecutorPool")
    public ThreadPoolTaskExecutor agentExecutorPool() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("agent-exec-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
