package com.blog.mq.consumer;

import com.blog.config.RabbitMQConfig;
import com.blog.mq.dto.SeckillOrderMessage;
import com.blog.service.SeckillOrderProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class SeckillOrderConsumer {

    private final SeckillOrderProcessor seckillOrderProcessor;

    @RabbitListener(queues = RabbitMQConfig.SECKILL_QUEUE, containerFactory = "rabbitListenerContainerFactory")
    public void onMessage(SeckillOrderMessage payload) {
        log.info("收到秒杀订单消息, orderId={}, userId={}, voucherId={}",
                payload.getOrderId(), payload.getUserId(), payload.getVoucherId());
        boolean ok = seckillOrderProcessor.processOrder(payload);
        if (!ok) {
            throw new IllegalStateException("秒杀订单处理失败, orderId=" + payload.getOrderId());
        }
        log.info("秒杀订单消费成功, orderId={}", payload.getOrderId());
    }

    @RabbitListener(queues = RabbitMQConfig.SECKILL_DLX_QUEUE, containerFactory = "rabbitListenerContainerFactory")
    public void onDlx(SeckillOrderMessage payload) {
        log.error("秒杀消息进入死信队列, orderId={}, userId={}, voucherId={}",
                payload.getOrderId(), payload.getUserId(), payload.getVoucherId());
    }
}
