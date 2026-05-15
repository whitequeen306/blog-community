package com.blog.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Milvus 向量库：建连、建 collection、写入与检索；未启用时回退 MySQL 词面检索。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.rag.milvus")
public class RagMilvusProperties {

    /** 设为 false 可完全关闭 Milvus（仅关键词回退）。默认 true，需本地或远端 Milvus 可达。 */
    private boolean enabled = true;

    private String host = "localhost";

    private int port = 19530;

    /** Zilliz Cloud / 网关鉴权时填写；本地可空 */
    private String token = "";

    private String collectionName = "assistant_rag_chunks";

    /** 与 DashScope 向量模型输出维度一致（如 text-embedding-v3 常用 1024）；须与 {@code spring.ai.dashscope.embedding-model} 所选模型的 dimension 对齐 */
    private int vectorDim = 1024;

    /** Milvus Lite / 云上 URI；若配置了则优先于 host:port */
    private String uri = "";

    /**
     * 两次 flush 之间的最小间隔（毫秒）。托管 Milvus 常见约 0.1 QPS（≈10s/次），默认略放宽以降低边界竞态。
     */
    private long minFlushIntervalMs = 12_000L;
}
