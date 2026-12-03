package com.office.ai.mq;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.office.ai.support.JsonUtils;

import jakarta.annotation.Resource;

/**
 * 异步执行链路消息投递（W5.2.1）。
 *
 * <p>统一使用直连交换机与同名路由键投递：计划阶段发 {@code agent.plan.queue}，
 * 步骤执行阶段发 {@code agent.execute.queue}；消息体为 {@link AgentMqMessage} 的 JSON。</p>
 */
@Component
public class AgentMqProducer {

    private static final Logger log = LoggerFactory.getLogger(AgentMqProducer.class);

    @Resource
    private RabbitTemplate rabbitTemplate;

    /** 投递计划生成消息，由 {@code AgentPlanConsumer} 消费 */
    public void publishPlan(Long executionId) {
        AgentMqMessage message = new AgentMqMessage(AgentMqMessage.TYPE_PLAN, executionId, null);
        rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, RabbitConfig.PLAN_QUEUE, JsonUtils.toJson(message));
        log.info("投递计划消息：execution={}，messageId={}", executionId, message.getMessageId());
    }

    /** 投递步骤执行（推进一轮）消息，由 {@code AgentExecuteConsumer} 消费 */
    public void publishExecute(Long executionId) {
        AgentMqMessage message = new AgentMqMessage(AgentMqMessage.TYPE_EXECUTE, executionId, null);
        rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, RabbitConfig.EXECUTE_QUEUE, JsonUtils.toJson(message));
        log.info("投递执行消息：execution={}，messageId={}", executionId, message.getMessageId());
    }
}
