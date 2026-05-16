package com.blog.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 秒杀与 AI 出卷 RabbitMQ 拓扑（交换机 / 队列 / 死信）集中声明。
 */
@Configuration
@Slf4j
public class RabbitMQConfig {

    public static final String SECKILL_EXCHANGE = "seckill.exchange";
    public static final String SECKILL_QUEUE = "seckill.queue";
    public static final String SECKILL_ROUTING_KEY = "seckill.order";
    public static final String SECKILL_DLX_EXCHANGE = "seckill.dlx.exchange";
    public static final String SECKILL_DLX_QUEUE = "seckill.dlx.queue";
    public static final String SECKILL_DLX_ROUTING_KEY = "seckill.dlx";

    public static final String EXAM_EXCHANGE = "exam.exchange";
    public static final String EXAM_QUEUE = "exam.queue";
    public static final String EXAM_ROUTING_KEY = "exam.generate";
    public static final String EXAM_DLX_EXCHANGE = "exam.dlx.exchange";
    public static final String EXAM_DLX_QUEUE = "exam.dlx.queue";
    public static final String EXAM_DLX_ROUTING_KEY = "exam.dlx";

    @Bean
    public MessageConverter jacksonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         MessageConverter messageConverter,
                                         RabbitPublisherCallbacks publisherCallbacks) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        template.setMandatory(true);
        template.setConfirmCallback(publisherCallbacks);
        template.setReturnsCallback(publisherCallbacks);
        return template;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            MessageConverter messageConverter) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setMessageConverter(messageConverter);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }

    @Bean
    public DirectExchange seckillExchange() {
        return new DirectExchange(SECKILL_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange seckillDlxExchange() {
        return new DirectExchange(SECKILL_DLX_EXCHANGE, true, false);
    }

    @Bean
    public Queue seckillQueue() {
        return QueueBuilder.durable(SECKILL_QUEUE)
                .deadLetterExchange(SECKILL_DLX_EXCHANGE)
                .deadLetterRoutingKey(SECKILL_DLX_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue seckillDlxQueue() {
        return QueueBuilder.durable(SECKILL_DLX_QUEUE).build();
    }

    @Bean
    public Binding seckillBinding(Queue seckillQueue, DirectExchange seckillExchange) {
        return BindingBuilder.bind(seckillQueue).to(seckillExchange).with(SECKILL_ROUTING_KEY);
    }

    @Bean
    public Binding seckillDlxBinding(Queue seckillDlxQueue, DirectExchange seckillDlxExchange) {
        return BindingBuilder.bind(seckillDlxQueue).to(seckillDlxExchange).with(SECKILL_DLX_ROUTING_KEY);
    }

    @Bean
    public DirectExchange examExchange() {
        return new DirectExchange(EXAM_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange examDlxExchange() {
        return new DirectExchange(EXAM_DLX_EXCHANGE, true, false);
    }

    @Bean
    public Queue examQueue() {
        return QueueBuilder.durable(EXAM_QUEUE)
                .deadLetterExchange(EXAM_DLX_EXCHANGE)
                .deadLetterRoutingKey(EXAM_DLX_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue examDlxQueue() {
        return QueueBuilder.durable(EXAM_DLX_QUEUE).build();
    }

    @Bean
    public Binding examBinding(Queue examQueue, DirectExchange examExchange) {
        return BindingBuilder.bind(examQueue).to(examExchange).with(EXAM_ROUTING_KEY);
    }

    @Bean
    public Binding examDlxBinding(Queue examDlxQueue, DirectExchange examDlxExchange) {
        return BindingBuilder.bind(examDlxQueue).to(examDlxExchange).with(EXAM_DLX_ROUTING_KEY);
    }
}
