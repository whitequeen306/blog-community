package com.blog.service.assistant;

import java.util.List;

/** 文本 → 向量；与 Milvus collection 维度一致。 */
public interface RagEmbeddingClient {

    /** 查询侧向量（DashScope 下使用 text_type=query）。 */
    List<Float> embed(String text);

    /** 文档侧批量向量；顺序与入参一致，单批最多 10 条由实现切分。 */
    List<List<Float>> embedDocuments(List<String> texts);
}
