-- 判卷结果归档（每用户每卷仅一条）：预览时恢复作答与成绩；禁止重复判卷。
-- 「是否含参考答案」由应用根据 paper_content 中题目是否带 answer 推断，不增加 tb_practice_paper 列。
--
-- 部署时在 MySQL 中手动执行本脚本一次即可，例如：
--   mysql -h %MYSQL_HOST% -P %MYSQL_PORT% -u %MYSQL_USER% -p %MYSQL_DATABASE% < scripts/practice-grade-record-schema.sql
-- （Linux/macOS 可将路径改为相对仓库的路径）

CREATE TABLE IF NOT EXISTS tb_practice_grade_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    paper_id BIGINT NOT NULL,
    user_answers_json LONGTEXT NOT NULL COMMENT '题号->作答 JSON',
    grading_json LONGTEXT NOT NULL COMMENT 'PracticeGradeResultVO JSON',
    mistakes_persisted INT NOT NULL DEFAULT 0,
    graded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_practice_grade_user_paper (user_id, paper_id),
    INDEX idx_grade_paper (paper_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
