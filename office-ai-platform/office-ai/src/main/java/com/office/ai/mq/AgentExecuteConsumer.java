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
 * 执行消息消费者（W5.2.3）。
 *
 * <p>消费 {@code agent.execute.queue}：调用编排器执行当前一轮就绪步骤；编排器在仍有
 * 待执行步骤时会自行投递下一条执行消息，形成自驱动的多轮调度，因此单条消息处理时间可控。</p>
 *
 * <p>确认策略：正常结束或执行已处于终态（幂等命中）直接 ACK；业务异常（计划为空、
 * 执行记录不存在等）不可重试，进入死信队列；数据库临时故障重回队列；其他异常转延迟队列重试。</p>
 */
@Component
public class AgentExecuteConsumer {

    private static final Logger log = LoggerFactory.getLogger(AgentExecuteConsumer.class);

    @Resource
    private Coordinator coordinator;

    @Resource
    private MqAckSupport ackSupport;

    @RabbitListener(queues = RabbitConfig.EXECUTE_QUEUE)
    public void onMessage(String payload, Channel channel,
                          @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {
        AgentMqMessage message;
        try {
            message = JsonUtils.fromJson(payload, AgentMqMessage.class);
        } catch (Exception e) {
            log.error("执行消息格式非法，进入死信队列：{}", payload, e);
            channel.basicNack(deliveryTag, false, false);
            return;
        }
        if (message == null || message.getExecutionId() == null) {
            log.error("执行消息缺少执行 ID，进入死信队列：{}", payload);
            channel.basicNack(deliveryTag, false, false);
            return;
        }
        try {
            coordinator.executeRound(message.getExecutionId());
            ackSupport.ack(channel, deliveryTag, "执行 " + message.getExecutionId());
        } catch (BusinessException e) {
            ackSupport.deadLetter(channel, deliveryTag, message,
                    "执行编排失败（" + e.getCode() + "）：" + e.getMessage());
        } catch (Exception e) {
            if (ackSupport.isDatabaseUnavailable(e)) {
                ackSupport.requeue(channel, deliveryTag, message, "数据库不可用：" + e.getMessage());
            } else {
                ackSupport.retry(channel, deliveryTag, message, e.getMessage());
            }
        }
    }
}
