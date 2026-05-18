package com.blog.config;

import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * AI 出卷专用线程池 + RabbitMQ 并行消费容器。
 * <p>
 * 瓶颈说明：默认 {@code rabbitListenerContainerFactory} 仅 1 个消费者线程，多卷/多用户会串行排队；
 * 本配置让多张试卷同时在不同线程上执行 {@link com.blog.service.PracticeService#processPaperGeneration}。
 */
@Configuration
@RequiredArgsConstructor
@Slf4j
public class PracticePaperGenerateExecutorConfig {

    public static final String EXECUTOR_BEAN_NAME = "practicePaperGenerateExecutor";
    public static final String EXAM_LISTENER_CONTAINER_FACTORY = "examRabbitListenerContainerFactory";

    private final PracticePaperGeneratePoolProperties poolProperties;

    /**
     * JDK {@link ThreadPoolExecutor} 七要素在此 Bean 中落地：
     * <ol>
     *   <li>corePoolSize — {@link #corePoolSize()}</li>
     *   <li>maximumPoolSize — {@link #maximumPoolSize()}</li>
     *   <li>keepAliveTime + unit — {@link #keepAliveSeconds()} + 秒</li>
     *   <li>workQueue — {@link #queueCapacity()} 的 LinkedBlockingQueue</li>
     *   <li>threadFactory — 命名线程 {@code practice-generate-N}</li>
     *   <li>rejectedExecutionHandler — CallerRunsPolicy（背压，避免静默丢任务）</li>
     * </ol>
     * （第 7 项「单位」与 keepAlive 绑定，由 Spring {@link ThreadPoolTaskExecutor} 封装。）
     */
    @Bean(name = EXECUTOR_BEAN_NAME)
    public ThreadPoolTaskExecutor practicePaperGenerateExecutor() {
        int core = normalizeCore(poolProperties.getCoreSize());
        int max = normalizeMax(core, poolProperties.getMaxSize());
        int queueCapacity = Math.max(0, poolProperties.getQueueCapacity());
        int keepAlive = Math.max(30, poolProperties.getKeepAliveSeconds());
        String prefix = poolProperties.getThreadNamePrefix();
        if (prefix == null || prefix.isBlank()) {
            prefix = "practice-generate-";
        }

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(core);
        executor.setMaxPoolSize(max);
        executor.setQueueCapacity(queueCapacity);
        executor.setKeepAliveSeconds(keepAlive);
        executor.setThreadNamePrefix(prefix);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(120);
        executor.setRejectedExecutionHandler(rejectedExecutionHandler());
        executor.initialize();

        log.info(
                "[practice/generate-pool] 已启动 core={} max={} queue={} keepAlive={}s prefix={} reject=CallerRuns",
                core, max, queueCapacity, keepAlive, prefix);
        return executor;
    }

    /**
     * 出卷队列专用监听容器：消费者线程来自 {@link #practicePaperGenerateExecutor()}，
     * 与线程池 core/max 对齐，prefetch=1 保证多卷公平分发。
     */
    @Bean(name = EXAM_LISTENER_CONTAINER_FACTORY)
    public SimpleRabbitListenerContainerFactory examRabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            MessageConverter messageConverter,
            ThreadPoolTaskExecutor practicePaperGenerateExecutor) {
        int core = normalizeCore(poolProperties.getCoreSize());
        int max = normalizeMax(core, poolProperties.getMaxSize());

        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setMessageConverter(messageConverter);
        // MANUAL 要求监听器显式 ack；当前 @RabbitListener 未注入 Acknowledgment，
        // 配合 prefetch=1 会导致 unacked 占满通道、后续出卷消息永不投递。
        factory.setAcknowledgeMode(AcknowledgeMode.AUTO);
        factory.setDefaultRequeueRejected(false);
        factory.setTaskExecutor(practicePaperGenerateExecutor);
        factory.setConcurrentConsumers(core);
        factory.setMaxConcurrentConsumers(max);
        factory.setPrefetchCount(1);

        log.info(
                "[practice/generate-pool] exam 监听容器 concurrent={}..{} prefetch=1",
                core, max);
        return factory;
    }

    private static RejectedExecutionHandler rejectedExecutionHandler() {
        return new ThreadPoolExecutor.CallerRunsPolicy();
    }

    private static int normalizeCore(int core) {
        return Math.max(1, Math.min(core, 16));
    }

    private static int normalizeMax(int core, int max) {
        int normalized = Math.max(core, max);
        return Math.min(normalized, 16);
    }
}
