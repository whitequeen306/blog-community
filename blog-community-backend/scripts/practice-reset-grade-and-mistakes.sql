-- 练习室「换判卷落库体系」后可选：清空判卷归档与错题本，与新逻辑一致从零开始。
-- 不删除试卷本身（tb_practice_paper）；仅清空归档与错题。
-- 在目标库执行一次即可（请先备份如需保留）。

SET NAMES utf8mb4;

TRUNCATE TABLE tb_practice_grade_record;
TRUNCATE TABLE tb_practice_mistake;

-- 若 MySQL 版本不支持 TRUNCATE 外键表，可改用：
-- DELETE FROM tb_practice_grade_record;
-- DELETE FROM tb_practice_mistake;
