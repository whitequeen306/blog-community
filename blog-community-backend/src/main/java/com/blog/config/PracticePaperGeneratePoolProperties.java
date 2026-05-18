package com.blog.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * AI 出卷并行度：线程池与 RabbitMQ 消费者数量共用本配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.practice.generate-pool")
public class PracticePaperGeneratePoolProperties {

    /**
     * 常驻并行出卷数（对应线程池 corePoolSize、监听器 concurrentConsumers）。
     */
    private int coreSize = 3;

    /**
     * 峰值并行出卷数（对应 maximumPoolSize、监听器 maxConcurrentConsumers）。
     */
    private int maxSize = 6;

    /**
     * 任务队列容量；满载后由拒绝策略处理。
     */
    private int queueCapacity = 32;

    /**
     * 非核心线程空闲存活时间（秒）。
     */
    private int keepAliveSeconds = 120;

    private String threadNamePrefix = "practice-generate-";
}
