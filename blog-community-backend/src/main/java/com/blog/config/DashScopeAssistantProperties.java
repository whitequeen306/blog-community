package com.blog.config;

import cn.hutool.core.util.StrUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 与 {@code spring.ai.dashscope} 共用 API Key / Base URL；助教专用向量与重排序模型名单独键读取。
 */
@Component
@RequiredArgsConstructor
public class DashScopeAssistantProperties {

    private final Environment environment;

    public String apiKey() {
        return StrUtil.blankToDefault(environment.getProperty("spring.ai.dashscope.api-key"), "").trim();
    }

    public String baseUrl() {
        String u = StrUtil.blankToDefault(environment.getProperty("spring.ai.dashscope.base-url"),
                "https://dashscope.aliyuncs.com").trim();
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    /** DashScope 文本向量模型，与 Milvus 维度一致（如 text-embedding-v3 默认 1024） */
    public String embeddingModel() {
        return StrUtil.blankToDefault(environment.getProperty("spring.ai.dashscope.embedding-model"),
                "text-embedding-v3").trim();
    }

    /** DashScope 文本重排序模型 */
    public String rerankModel() {
        return StrUtil.blankToDefault(environment.getProperty("spring.ai.dashscope.rerank-model"),
                "gte-rerank-v2").trim();
    }
}
