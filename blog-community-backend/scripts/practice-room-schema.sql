CREATE TABLE IF NOT EXISTS tb_practice_paper (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    topic VARCHAR(200) NOT NULL,
    difficulty VARCHAR(20) NOT NULL,
    question_count INT NOT NULL,
    question_types JSON NOT NULL,
    status VARCHAR(20) NOT NULL,
    paper_content LONGTEXT NULL,
    file_id BIGINT NULL,
    error_message VARCHAR(500) NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    is_deleted TINYINT NOT NULL DEFAULT 0,
    INDEX idx_practice_user_time (user_id, create_time),
    INDEX idx_practice_status (status),
    INDEX idx_practice_file (file_id)
);

CREATE TABLE IF NOT EXISTS tb_corpus_document (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    title VARCHAR(255) NOT NULL,
    source_file_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ready',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    is_deleted TINYINT NOT NULL DEFAULT 0,
    INDEX idx_corpus_doc_file (source_file_id),
    INDEX idx_corpus_doc_status (status)
);

CREATE TABLE IF NOT EXISTS tb_corpus_chunk (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    document_id BIGINT NOT NULL,
    chunk_index INT NOT NULL,
    chunk_text MEDIUMTEXT NOT NULL,
    text_length INT NOT NULL DEFAULT 0,
    topic_tags VARCHAR(255) NULL,
    difficulty_hint VARCHAR(20) NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    is_deleted TINYINT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_doc_chunk_idx (document_id, chunk_index),
    INDEX idx_chunk_doc (document_id),
    INDEX idx_chunk_diff (difficulty_hint)
);
