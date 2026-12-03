package com.office.ai.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Agent 执行线程池配置（W4.4.3 / W4.4.5）。
 *
 * <p>{@code agentExecutorPool} 用于并行派发无依赖步骤；
 * {@code agentStepExecutorPool} 承载单步骤的 Agent 调用，使执行器能够对单次调用
 * 施加 30 秒超时并取消超时任务，避免调度线程被阻塞。</p>
 */
@Configuration
public class AgentExecutorConfig {

    @Bean(name = "agentExecutorPool")
    public ThreadPoolTaskExecutor agentExecutorPool() {
        return buildPool("agent-exec-", 4, 8, 100);
    }

    @Bean(name = "agentStepExecutorPool")
    public ThreadPoolTaskExecutor agentStepExecutorPool() {
        return buildPool("agent-step-", 4, 8, 100);
    }

    private ThreadPoolTaskExecutor buildPool(String prefix, int corePoolSize, int maxPoolSize, int queueCapacity) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix(prefix);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
