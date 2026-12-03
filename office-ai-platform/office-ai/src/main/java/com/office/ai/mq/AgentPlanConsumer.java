package com.office.ai.mq;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import com.office.ai.coordinator.Coordinator;
import com.office.ai.support.JsonUtils;
import com.office.common.exception.BusinessException;
import com.rabbitmq.client.Channel;

import jakarta.annotation.Resource;

/**
 * 计划消息消费者（W5.2.2）。
 *
 * <p>消费 {@code agent.plan.queue}：解析消息 → 调用编排器生成并落库计划 → 确认。
 * 计划校验失败等业务异常表示该需求无法规划，执行已置 FAILED，直接确认避免无意义重试；
 * 数据库等临时故障重回队列；其他异常按次数转延迟队列重试，超限进死信队列。</p>
 */
@Component
public class AgentPlanConsumer {

    private static final Logger log = LoggerFactory.getLogger(AgentPlanConsumer.class);

    @Resource
    private Coordinator coordinator;

    @Resource
    private MqAckSupport ackSupport;

    @RabbitListener(queues = RabbitConfig.PLAN_QUEUE)
    public void onMessage(String payload, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {
        AgentMqMessage message;
        try {
            message = JsonUtils.fromJson(payload, AgentMqMessage.class);
        } catch (Exception e) {
            log.error("计划消息格式非法，进入死信队列：{}", payload, e);
            channel.basicNack(deliveryTag, false, false);
            return;
        }
        if (message == null || message.getExecutionId() == null) {
            log.error("计划消息缺少执行 ID，进入死信队列：{}", payload);
            channel.basicNack(deliveryTag, false, false);
            return;
        }
        try {
            coordinator.planExecution(message.getExecutionId());
            ackSupport.ack(channel, deliveryTag, "计划 " + message.getExecutionId());
        } catch (BusinessException e) {
            log.warn("执行 {} 计划生成失败（{}），不再重试", message.getExecutionId(), e.getMessage());
            ackSupport.ack(channel, deliveryTag, "计划失败 " + message.getExecutionId());
        } catch (Exception e) {
            if (ackSupport.isDatabaseUnavailable(e)) {
                ackSupport.requeue(channel, deliveryTag, message, "数据库不可用：" + e.getMessage());
            } else if (message.getAttempt() + 1 >= MqAckSupport.MAX_ATTEMPTS) {
                // 重试次数耗尽：执行置 FAILED 后进死信（W5.4.1）
                coordinator.markFailed(message.getExecutionId(), "计划消息重试次数已用尽：" + e.getMessage());
                ackSupport.deadLetter(channel, deliveryTag, message, e.getMessage());
            } else {
                ackSupport.retry(channel, deliveryTag, message, e.getMessage());
            }
        }
    }
}
