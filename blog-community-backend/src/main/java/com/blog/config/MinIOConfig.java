package com.blog.config;

import io.minio.MinioClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MinIOConfig {
    @Value ("${minio.endpoint}")
    private String endpoint;
    @Value ("${minio.access-key}")
    private String accessKey;
    @Value ("${minio.secret-key}")
    private String secretKey;

    @Bean
    public MinioClient minioClient() {
        return MinioClient.builder()
                .endpoint(normalizeEndpoint(endpoint))
                .credentials(accessKey, secretKey)
                .build();
    }

    private String normalizeEndpoint(String raw) {
        if (raw == null || raw.isBlank()) {
            return "http://localhost:9000";
        }
        String v = raw.trim();
        if (v.startsWith("http://") || v.startsWith("https://")) {
            return v;
        }
        return "http://" + v;
    }
}
