package com.blog.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * RAG 检索：向量粗召回、词面通道、RRF 混合、DashScope Rerank、Query 改写等开关。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.rag.retrieval")
public class RagRetrievalProperties {

    /** Milvus 单向量检索 TopK（较大，用于粗召回） */
    private int coarseTopK = 80;

    /** 多查询变体合并后进入精排的上限（避免过大） */
    private int coarseMergeCap = 120;

    /** 精排后喂给模型的片段数 */
    private int finalTopK = 8;

    /** RRF 融合常数 k（常见 60）；越大则排名靠后的命中在融合中衰减越慢 */
    private int rrfK = 60;

    /** 词面通道单独排序后参与 RRF 的头部条数（与向量路互补，宜 ≥ finalTopK） */
    private int lexicalPoolTopL = 80;

    /** RRF 中向量通道权重 */
    private double hybridDenseRrfWeight = 1.0;

    /** RRF 中词面通道权重 */
    private double hybridLexicalRrfWeight = 1.0;

    /**
     * 分块数超过该阈值时，词面通道先做强筛再算分，避免极多块时全表扫分。
     */
    private int lexicalFastFilterChunkThreshold = 800;

    /** 历史：向量/词面线性融合权重；当前精排前序为 RRF，两项可留作兼容或后续加权 RRF 扩展 */
    private double vectorWeight = 0.72;

    private double lexicalWeight = 0.28;

    /** 是否把最近用户轮次拼进检索 query（Query 上下文扩展） */
    private boolean queryContextRewrite = true;

    /** 参与拼进检索的上文用户消息条数（仅 user） */
    private int historyUserTurns = 2;

    /** 额外造 1~2 条「子查询」：从当前问句按标点切分，用于多路召回（轻量 Query 扩展） */
    private boolean subQueryExpansion = true;
}
