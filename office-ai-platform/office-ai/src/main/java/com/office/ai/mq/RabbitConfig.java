package com.office.ai.mq;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ 拓扑声明（W5.1.1）。
 *
 * <p>统一使用直连交换机 {@code agent.exchange}，四类队列以同名 routing key 绑定：</p>
 * <ul>
 *   <li>{@code agent.plan.queue}：接收「生成计划」消息，解析失败或不可重试的异常进死信；</li>
 *   <li>{@code agent.execute.queue}：接收「执行步骤/推进执行」消息，异常进死信；</li>
 *   <li>{@code agent.retry.queue}：延迟队列，消息 5 秒 TTL 到期后死信回 {@code agent.execute.queue} 实现重试；</li>
 *   <li>{@code agent.dead.queue}：死信队列，保存重试耗尽或不可重试的消息，供人工排查与补偿。</li>
 * </ul>
 *
 * <p>所有队列均为持久化队列，消息默认持久化，保证 Broker 重启后不丢消息。</p>
 */
@Configuration
public class RabbitConfig {

    /** 业务交换机（直连） */
    public static final String EXCHANGE = "agent.exchange";

    /** 计划生成队列与路由键 */
    public static final String PLAN_QUEUE = "agent.plan.queue";

    /** 步骤执行队列与路由键 */
    public static final String EXECUTE_QUEUE = "agent.execute.queue";

    /** 延迟重试队列与路由键 */
    public static final String RETRY_QUEUE = "agent.retry.queue";

    /** 死信队列与路由键 */
    public static final String DEAD_QUEUE = "agent.dead.queue";

    /** 重试延迟（毫秒），到期后由 Broker 死信回执行队列 */
    public static final int RETRY_DELAY_MS = 5000;

    /** 死信交换机与业务交换机共用，仅路由键不同 */
    public static final String DEAD_ROUTING_KEY = DEAD_QUEUE;

    @Bean
    public DirectExchange agentExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue agentPlanQueue() {
        return QueueBuilder.durable(PLAN_QUEUE)
                .deadLetterExchange(EXCHANGE)
                .deadLetterRoutingKey(DEAD_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue agentExecuteQueue() {
        return QueueBuilder.durable(EXECUTE_QUEUE)
                .deadLetterExchange(EXCHANGE)
                .deadLetterRoutingKey(DEAD_ROUTING_KEY)
                .build();
    }

    /** 延迟队列：不设置消费者，仅靠 TTL 到期后死信回执行队列 */
    @Bean
    public Queue agentRetryQueue() {
        return QueueBuilder.durable(RETRY_QUEUE)
                .ttl(RETRY_DELAY_MS)
                .deadLetterExchange(EXCHANGE)
                .deadLetterRoutingKey(EXECUTE_QUEUE)
                .build();
    }

    @Bean
    public Queue agentDeadQueue() {
        return QueueBuilder.durable(DEAD_QUEUE).build();
    }

    @Bean
    public Binding agentPlanBinding(DirectExchange agentExchange, Queue agentPlanQueue) {
        return BindingBuilder.bind(agentPlanQueue).to(agentExchange).with(PLAN_QUEUE);
    }

    @Bean
    public Binding agentExecuteBinding(DirectExchange agentExchange, Queue agentExecuteQueue) {
        return BindingBuilder.bind(agentExecuteQueue).to(agentExchange).with(EXECUTE_QUEUE);
    }

    @Bean
    public Binding agentRetryBinding(DirectExchange agentExchange, Queue agentRetryQueue) {
        return BindingBuilder.bind(agentRetryQueue).to(agentExchange).with(RETRY_QUEUE);
    }

    @Bean
    public Binding agentDeadBinding(DirectExchange agentExchange, Queue agentDeadQueue) {
        return BindingBuilder.bind(agentDeadQueue).to(agentExchange).with(DEAD_ROUTING_KEY);
    }
}
