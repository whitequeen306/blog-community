-- 练习室：区分闭卷 / 研读（避免闭卷仅因选择题标答落库而被误判为「含参考答案」）
ALTER TABLE tb_practice_paper
    ADD COLUMN include_answers TINYINT(1) NULL COMMENT '研读卷=1 闭卷=0' AFTER status;
