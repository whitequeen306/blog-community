package com.blog.mq;

import com.blog.config.RabbitMQConfig;
import com.blog.mq.dto.ExamGenerateMessage;
import com.blog.mq.dto.SeckillOrderMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class MqMessageSender {

    private final RabbitTemplate rabbitTemplate;

    public void sendSeckillOrder(SeckillOrderMessage message) {
        String correlationId = UUID.randomUUID().toString();
        log.info("发送秒杀订单消息, correlationId={}, orderId={}, userId={}, voucherId={}",
                correlationId, message.getOrderId(), message.getUserId(), message.getVoucherId());
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.SECKILL_EXCHANGE,
                RabbitMQConfig.SECKILL_ROUTING_KEY,
                message,
                new CorrelationData(correlationId));
    }

    public void sendExamGenerate(ExamGenerateMessage message) {
        String correlationId = UUID.randomUUID().toString();
        log.info("发送 AI 出卷消息, correlationId={}, paperId={}, userId={}, hasTypeCounts={}",
                correlationId, message.getPaperId(), message.getUserId(), message.getTypeCountsJson() != null);
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.EXAM_EXCHANGE,
                RabbitMQConfig.EXAM_ROUTING_KEY,
                message,
                new CorrelationData(correlationId));
    }
}
