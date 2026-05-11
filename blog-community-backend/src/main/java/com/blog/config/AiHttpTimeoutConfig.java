package com.blog.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class AiHttpTimeoutConfig {

    @Value("${app.ai.connect-timeout-ms:15000}")
    private int connectTimeoutMs;

    @Value("${app.ai.read-timeout-ms:120000}")
    private int readTimeoutMs;

    /**
     * 为 Spring AI OpenAI 兼容调用提供更长的 HTTP 超时，避免长题量场景超时。
     */
    @Bean
    @Primary
    public RestClient.Builder aiRestClientBuilder() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeoutMs);
        requestFactory.setReadTimeout(readTimeoutMs);
        return RestClient.builder().requestFactory(requestFactory);
    }
}
