-- 练习室错题本：判卷后对未满分题目归档；同一用户+试卷+题号仅保留最新一条（应用层先删后插）。
CREATE TABLE IF NOT EXISTS tb_practice_mistake (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    question_no INT NOT NULL COMMENT '题号（与题库 no 对齐）',
    question_type VARCHAR(32) NOT NULL,
    stem TEXT NOT NULL COMMENT '题干',
    options_json TEXT NULL COMMENT '选择题选项 JSON 数组',
    user_answer TEXT NULL COMMENT '用户作答（可为 JSON 文本）',
    correct_answer TEXT NULL COMMENT '标准答案',
    score INT NOT NULL DEFAULT 0 COMMENT '得分（与模型输出一致，整数）',
    max_score INT NOT NULL DEFAULT 0 COMMENT '满分',
    feedback TEXT NULL COMMENT '评语',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_mistake_user_time (user_id, create_time),
    INDEX idx_mistake_paper (paper_id),
    INDEX idx_mistake_user_paper_qno (user_id, paper_id, question_no)
);
