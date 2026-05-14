CREATE TABLE IF NOT EXISTS tb_practice_paper (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    topic VARCHAR(200) NOT NULL,
    difficulty VARCHAR(20) NOT NULL,
    question_count INT NOT NULL,
    question_types JSON NOT NULL,
    status VARCHAR(20) NOT NULL,
    include_answers TINYINT(1) NULL COMMENT '研读卷=1 闭卷=0',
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
