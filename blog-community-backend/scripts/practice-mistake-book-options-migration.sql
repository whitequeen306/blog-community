-- 错题本：选择题保留选项 JSON，便于前端展示完整题干上下文（可重复执行）。
-- 若列已存在则跳过，避免重复执行报错。

SET @db := DATABASE();
SET @exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db
      AND TABLE_NAME = 'tb_practice_mistake'
      AND COLUMN_NAME = 'options_json'
);
SET @sql := IF(
    @exists = 0,
    'ALTER TABLE tb_practice_mistake ADD COLUMN options_json TEXT NULL COMMENT ''选择题 options 的 JSON 数组（与 PracticeQuestionVO.options 一致）'' AFTER stem',
    'SELECT 1 AS options_json_column_already_exists'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
