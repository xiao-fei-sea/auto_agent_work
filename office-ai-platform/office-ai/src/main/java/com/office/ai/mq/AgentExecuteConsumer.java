package com.office.ai.mq;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import com.office.ai.agent.ExecutionStatus;
import com.office.ai.coordinator.Coordinator;
import com.office.ai.entity.AgentExecution;
import com.office.ai.mapper.AgentExecutionMapper;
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
 *
 * <p>消费幂等（W5.2.4）：执行主表已终态或步骤已成功时不再重复执行；步骤幂等键
 * {@code executionId:stepCode} 由编排器落库，步骤执行器在成功态直接返回历史结果。</p>
 */
@Component
public class AgentExecuteConsumer {

    private static final Logger log = LoggerFactory.getLogger(AgentExecuteConsumer.class);

    @Resource
    private Coordinator coordinator;

    @Resource
    private AgentExecutionMapper executionMapper;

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
            // 消费幂等（W5.2.4）：执行记录不存在或已终态时直接确认，避免重复执行产生重复业务数据
            AgentExecution execution = executionMapper.selectById(message.getExecutionId());
            if (execution == null) {
                ackSupport.deadLetter(channel, deliveryTag, message,
                        "执行记录不存在：" + message.getExecutionId());
                return;
            }
            ExecutionStatus status = ExecutionStatus.of(execution.getStatus());
            if (status == null || status.isTerminal()) {
                log.info("执行 {} 已处于终态 {}，重复消息直接确认", message.getExecutionId(), execution.getStatus());
                ackSupport.ack(channel, deliveryTag, "幂等跳过 " + message.getExecutionId());
                return;
            }
            coordinator.executeRound(message.getExecutionId());
            ackSupport.ack(channel, deliveryTag, "执行 " + message.getExecutionId());
        } catch (BusinessException e) {
            ackSupport.deadLetter(channel, deliveryTag, message,
                    "执行编排失败（" + e.getCode() + "）：" + e.getMessage());
        } catch (Exception e) {
            if (ackSupport.isDatabaseUnavailable(e)) {
                ackSupport.requeue(channel, deliveryTag, message, "数据库不可用：" + e.getMessage());
            } else if (message.getAttempt() + 1 >= MqAckSupport.MAX_ATTEMPTS) {
                // 重试次数耗尽：执行置 FAILED 后进死信，避免记录长期停留在 RUNNING（W5.4.1）
                coordinator.markFailed(message.getExecutionId(), "执行消息重试次数已用尽：" + e.getMessage());
                ackSupport.deadLetter(channel, deliveryTag, message, e.getMessage());
            } else {
                ackSupport.retry(channel, deliveryTag, message, e.getMessage());
            }
        }
    }
}
