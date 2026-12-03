package com.office.ai.mq;

import java.io.IOException;
import java.sql.SQLException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import com.office.ai.support.JsonUtils;
import com.rabbitmq.client.Channel;

import jakarta.annotation.Resource;

/**
 * 消息确认与失败补偿（W5.1.3）。
 *
 * <p>消费者处理结果统一按以下策略落定：</p>
 * <ul>
 *   <li>成功或业务已终结（幂等命中）→ {@link #ack}；</li>
 *   <li>可重试失败且未超过次数 → 转入延迟队列后 ACK，到期由 Broker 死信回执行队列；</li>
 *   <li>不可重试或重试次数耗尽 → {@link #deadLetter}（basicNack 不重回队列，经 DLX 进死信队列）；</li>
 *   <li>数据库暂时不可用 → {@link #requeue}（basicNack 重回队列，等待下次投递）。</li>
 * </ul>
 */
@Component
public class MqAckSupport {

    private static final Logger log = LoggerFactory.getLogger(MqAckSupport.class);

    /** 单条消息最大投递次数（含首次） */
    public static final int MAX_ATTEMPTS = 3;

    @Resource
    private RabbitTemplate rabbitTemplate;

    /** 确认消费 */
    public void ack(Channel channel, long deliveryTag, String scene) throws IOException {
        channel.basicAck(deliveryTag, false);
        log.debug("消息已确认：{}，tag={}", scene, deliveryTag);
    }

    /**
     * 可重试失败：未超过次数则转延迟队列（到期回到执行队列），否则进死信队列。
     */
    public void retry(Channel channel, long deliveryTag, AgentMqMessage message, String reason) throws IOException {
        if (message.getAttempt() + 1 >= MAX_ATTEMPTS) {
            log.warn("消息 {} 已投递 {} 次仍失败（{}），转入死信队列",
                    message.getMessageId(), message.getAttempt() + 1, reason);
            deadLetter(channel, deliveryTag, message, reason);
            return;
        }
        AgentMqMessage next = message.nextAttempt();
        rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, RabbitConfig.RETRY_QUEUE, JsonUtils.toJson(next));
        channel.basicAck(deliveryTag, false);
        log.warn("消息 {} 第 {} 次处理失败（{}），{} 秒后重试", message.getMessageId(), next.getAttempt(),
                reason, RabbitConfig.RETRY_DELAY_MS / 1000);
    }

    /** 不可重试失败：拒绝并不重回队列，由队列 DLX 路由到死信队列 */
    public void deadLetter(Channel channel, long deliveryTag, AgentMqMessage message, String reason) throws IOException {
        log.error("消息 {} 处理失败且不可重试（{}），进入死信队列", message.getMessageId(), reason);
        channel.basicNack(deliveryTag, false, false);
    }

    /** 数据库不可用等临时故障：重回队列等待再次投递，不计入业务重试次数 */
    public void requeue(Channel channel, long deliveryTag, AgentMqMessage message, String reason) throws IOException {
        log.warn("消息 {} 因临时故障重回队列：{}", message.getMessageId(), reason);
        channel.basicNack(deliveryTag, false, true);
    }

    /** 异常链中是否存在数据库访问异常，用于判定是否属于可重投的临时故障 */
    public boolean isDatabaseUnavailable(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SQLException || current instanceof DataAccessException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
