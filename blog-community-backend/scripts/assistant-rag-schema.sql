-- AI 助教：文档元数据（MySQL）+ MinIO + Milvus 向量（chunk_id 与 tb_assistant_chunk.id 对齐，collection 由后端自动创建）
-- Milvus Collection 向量维度与 app.rag.milvus.vector-dim、spring.ai.dashscope.embedding-model 输出维度一致

CREATE TABLE IF NOT EXISTS tb_assistant_session (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id         BIGINT       NOT NULL,
    title           VARCHAR(256) NULL,
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_sess_user_time (user_id, create_time)
);

CREATE TABLE IF NOT EXISTS tb_assistant_message (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    session_id      BIGINT       NOT NULL,
    role            VARCHAR(32)  NOT NULL COMMENT 'system|user|assistant|tool',
    content         MEDIUMTEXT   NOT NULL,
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_msg_session (session_id, create_time)
);

CREATE TABLE IF NOT EXISTS tb_assistant_document (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id         BIGINT       NOT NULL,
    file_id         BIGINT       NOT NULL COMMENT 'tb_file_resource.id（MinIO 对象）',
    origin_name     VARCHAR(512) NOT NULL,
    mime_type       VARCHAR(256) NULL,
    status          VARCHAR(32)  NOT NULL DEFAULT 'processing' COMMENT 'processing|ready|failed',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_adoc_user_time (user_id, create_time)
);

CREATE TABLE IF NOT EXISTS tb_assistant_chunk (
    id                  BIGINT PRIMARY KEY AUTO_INCREMENT,
    document_id          BIGINT       NOT NULL,
    chunk_index          INT          NOT NULL,
    chunk_text           MEDIUMTEXT   NOT NULL,
    milvus_collection    VARCHAR(256) NULL COMMENT '写入 Milvus 的 collection 名称',
    milvus_vector_id     VARCHAR(512) NULL COMMENT 'Milvus 主键/占位 id',
    create_time          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_achunk_doc (document_id),
    UNIQUE KEY uk_achunk_doc_ix (document_id, chunk_index)
);
