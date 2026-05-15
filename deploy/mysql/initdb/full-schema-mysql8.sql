-- =============================================================================
-- Blog Community 全量建表脚本（MySQL 8.0+，utf8mb4）
-- 依据：实体 @TableName / 字段、Mapper 裸 SQL、原 practice/assistant 分脚本已合并为本文件
-- 执行前请确认库名；默认与 application.yml 一致：blog_community
-- 示例：mysql -h127.0.0.1 -P3306 -uroot -p < scripts/full-schema-mysql8.sql
-- （勿将生产密码写入仓库；本文件不含密码）
-- =============================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

CREATE DATABASE IF NOT EXISTS `blog_community`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE `blog_community`;

-- ----------------------------------------------------------------------------- 
-- 用户
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_user`;
CREATE TABLE `tb_user` (
  `id`              BIGINT       NOT NULL COMMENT '主键（雪花，应用 ASSIGN_ID 写入）',
  `phone`           VARCHAR(20)  NOT NULL COMMENT '手机号',
  `password`        VARCHAR(255) NOT NULL DEFAULT '' COMMENT 'BCrypt 密码哈希',
  `nickname`        VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '昵称',
  `avatar`          VARCHAR(512) NULL DEFAULT NULL COMMENT '头像 URL',
  `intro`           VARCHAR(512) NULL DEFAULT NULL COMMENT '简介',
  `vip_status`      TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否 VIP：0 否 1 是',
  `create_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 否 1 是',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_phone` (`phone`),
  KEY `idx_user_create` (`create_time`),
  KEY `idx_user_deleted` (`is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- ----------------------------------------------------------------------------- 
-- 分类
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_category`;
CREATE TABLE `tb_category` (
  `id`          BIGINT       NOT NULL COMMENT '主键（雪花）',
  `name`        VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '分类名称',
  `sort`        INT          NOT NULL DEFAULT 0 COMMENT '排序权重',
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`  TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_category_sort` (`sort`),
  KEY `idx_category_deleted` (`is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='文章分类';

-- ----------------------------------------------------------------------------- 
-- 文件资源（MinIO 元数据）
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_file_resource`;
CREATE TABLE `tb_file_resource` (
  `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `bucket`       VARCHAR(128) NOT NULL DEFAULT '' COMMENT 'MinIO bucket',
  `object_key`   VARCHAR(512) NOT NULL DEFAULT '' COMMENT '对象键',
  `origin_name`  VARCHAR(512) NULL DEFAULT NULL COMMENT '原始文件名',
  `content_type` VARCHAR(128) NULL DEFAULT NULL COMMENT 'MIME',
  `size`         BIGINT       NOT NULL DEFAULT 0 COMMENT '字节大小',
  `etag`         VARCHAR(128) NULL DEFAULT NULL COMMENT 'ETag',
  `biz_type`     VARCHAR(64)  NULL DEFAULT NULL COMMENT '业务类型',
  `uploader_id`  BIGINT       NULL DEFAULT NULL COMMENT '上传用户 ID',
  `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_file_uploader` (`uploader_id`),
  KEY `idx_file_biz` (`biz_type`),
  KEY `idx_file_create` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='对象存储文件元数据';

-- ----------------------------------------------------------------------------- 
-- 文章
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_article`;
CREATE TABLE `tb_article` (
  `id`            BIGINT        NOT NULL COMMENT '主键（雪花）',
  `user_id`       BIGINT        NOT NULL COMMENT '作者用户 ID',
  `category_id`   BIGINT        NOT NULL COMMENT '分类 ID',
  `title`         VARCHAR(200)  NOT NULL DEFAULT '' COMMENT '标题',
  `cover_url`     VARCHAR(512)  NULL DEFAULT NULL COMMENT '封面 URL',
  `visible`       VARCHAR(16)   NOT NULL DEFAULT 'public' COMMENT '可见性：public / vip',
  `price`         INT           NOT NULL DEFAULT 0 COMMENT 'VIP 单篇价格（分或元整型，与业务一致）',
  `content`       LONGTEXT      NOT NULL COMMENT 'Markdown 正文',
  `read_count`    INT           NOT NULL DEFAULT 0 COMMENT '阅读数',
  `like_count`    INT           NOT NULL DEFAULT 0 COMMENT '点赞数',
  `comment_count` INT           NOT NULL DEFAULT 0 COMMENT '评论数（预留）',
  `create_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`    TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_article_user` (`user_id`),
  KEY `idx_article_category` (`category_id`),
  KEY `idx_article_create` (`create_time`),
  KEY `idx_article_visible` (`visible`),
  KEY `idx_article_deleted` (`is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='文章';

-- ----------------------------------------------------------------------------- 
-- 关注
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_follow`;
CREATE TABLE `tb_follow` (
  `id`             BIGINT    NOT NULL COMMENT '主键（雪花）',
  `user_id`        BIGINT    NOT NULL COMMENT '关注方用户 ID',
  `follow_user_id` BIGINT    NOT NULL COMMENT '被关注用户 ID',
  `create_time`    DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `is_deleted`     TINYINT   NOT NULL DEFAULT 0 COMMENT '逻辑删除：取关为 1',
  PRIMARY KEY (`id`),
  KEY `idx_follow_user` (`user_id`, `is_deleted`),
  KEY `idx_follow_target` (`follow_user_id`, `is_deleted`),
  KEY `idx_follow_pair` (`user_id`, `follow_user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户关注关系';

-- ----------------------------------------------------------------------------- 
-- 点赞
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_like_record`;
CREATE TABLE `tb_like_record` (
  `id`          BIGINT    NOT NULL COMMENT '主键（雪花）',
  `user_id`     BIGINT    NOT NULL,
  `article_id`  BIGINT    NOT NULL,
  `create_time` DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `is_deleted`  TINYINT   NOT NULL DEFAULT 0 COMMENT '逻辑删除：取消赞为 1',
  PRIMARY KEY (`id`),
  KEY `idx_like_user` (`user_id`, `is_deleted`),
  KEY `idx_like_article` (`article_id`, `is_deleted`),
  KEY `idx_like_user_article` (`user_id`, `article_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='文章点赞记录';

-- ----------------------------------------------------------------------------- 
-- 秒杀券定义
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_seckill_voucher`;
CREATE TABLE `tb_seckill_voucher` (
  `id`             BIGINT          NOT NULL COMMENT '主键（雪花）',
  `voucher_id`     BIGINT          NOT NULL COMMENT '券业务 ID（与订单、库存脚本一致）',
  `title`          VARCHAR(200)    NOT NULL DEFAULT '' COMMENT '标题',
  `coupon_desc`    VARCHAR(512)    NULL DEFAULT NULL COMMENT '描述',
  `price`          DECIMAL(10, 2)  NOT NULL DEFAULT 0.00 COMMENT '秒杀价',
  `original_price` DECIMAL(10, 2)  NOT NULL DEFAULT 0.00 COMMENT '原价',
  `cover_url`      VARCHAR(512)    NULL DEFAULT NULL,
  `stock`          INT             NOT NULL DEFAULT 0 COMMENT '库存',
  `begin_time`     DATETIME        NOT NULL COMMENT '开始时间',
  `end_time`       DATETIME        NOT NULL COMMENT '结束时间',
  `create_time`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`     TINYINT         NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_seckill_voucher` (`voucher_id`),
  KEY `idx_seckill_time` (`begin_time`, `end_time`),
  KEY `idx_seckill_deleted` (`is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='秒杀券';

-- ----------------------------------------------------------------------------- 
-- 秒杀券订单（用户持有券 / 核销逻辑删）
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_voucher_order`;
CREATE TABLE `tb_voucher_order` (
  `id`          BIGINT    NOT NULL COMMENT '主键（雪花，应用 INPUT 写入）',
  `user_id`     BIGINT    NOT NULL,
  `voucher_id`  BIGINT    NOT NULL COMMENT '对应 tb_seckill_voucher.voucher_id',
  `create_time` DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `is_deleted`  TINYINT   NOT NULL DEFAULT 0 COMMENT '核销后置 1',
  PRIMARY KEY (`id`),
  KEY `idx_vorder_user` (`user_id`, `is_deleted`),
  KEY `idx_vorder_voucher` (`voucher_id`, `is_deleted`),
  KEY `idx_vorder_user_voucher` (`user_id`, `voucher_id`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='秒杀券订单';

-- ----------------------------------------------------------------------------- 
-- VIP 文章单篇购买记录（INSERT IGNORE 幂等依赖唯一键）
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_article_purchase`;
CREATE TABLE `tb_article_purchase` (
  `id`          BIGINT    NOT NULL COMMENT '主键（雪花）',
  `user_id`     BIGINT    NOT NULL,
  `article_id`  BIGINT    NOT NULL,
  `pay_amount`  INT       NOT NULL DEFAULT 0 COMMENT '实付金额',
  `create_time` DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `is_deleted`  TINYINT   NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_article_purchase_user_article` (`user_id`, `article_id`),
  KEY `idx_ap_article` (`article_id`),
  KEY `idx_ap_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='VIP 文章单篇购买';

-- ----------------------------------------------------------------------------- 
-- AI 练习室：试卷
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_practice_paper`;
CREATE TABLE `tb_practice_paper` (
  `id`              BIGINT      NOT NULL AUTO_INCREMENT,
  `user_id`         BIGINT      NOT NULL,
  `topic`           VARCHAR(200) NOT NULL COMMENT '出题主题',
  `difficulty`      VARCHAR(20)  NOT NULL COMMENT '难度：easy/medium/hard',
  `question_count`  INT         NOT NULL COMMENT '总题数',
  `question_types`  JSON        NOT NULL COMMENT '题型 JSON 数组，如 [\"choice\",\"short\"]',
  `status`          VARCHAR(20) NOT NULL COMMENT 'generating/success/failed 等',
  `include_answers` TINYINT(1)  NULL DEFAULT NULL COMMENT '研读卷=1 闭卷=0',
  `paper_content`   LONGTEXT    NULL COMMENT '题目 JSON',
  `file_id`         BIGINT      NULL COMMENT '关联 tb_file_resource',
  `error_message`   VARCHAR(500) NULL,
  `create_time`     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted`      TINYINT     NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_practice_user_time` (`user_id`, `create_time`),
  KEY `idx_practice_status` (`status`),
  KEY `idx_practice_file` (`file_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='练习室试卷';

-- ----------------------------------------------------------------------------- 
-- AI 练习室：判卷归档（每用户每卷一条）
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_practice_grade_record`;
CREATE TABLE `tb_practice_grade_record` (
  `id`                   BIGINT   NOT NULL AUTO_INCREMENT,
  `user_id`              BIGINT   NOT NULL,
  `paper_id`             BIGINT   NOT NULL,
  `user_answers_json`    LONGTEXT NOT NULL COMMENT '题号->作答 JSON',
  `grading_json`         LONGTEXT NOT NULL COMMENT 'PracticeGradeResultVO JSON',
  `mistakes_persisted`   INT      NOT NULL DEFAULT 0 COMMENT '写入错题本条数',
  `graded_at`            DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_practice_grade_user_paper` (`user_id`, `paper_id`),
  KEY `idx_grade_paper` (`paper_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='练习室判卷记录';

-- ----------------------------------------------------------------------------- 
-- AI 练习室：错题本
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_practice_mistake`;
CREATE TABLE `tb_practice_mistake` (
  `id`              BIGINT      NOT NULL AUTO_INCREMENT,
  `user_id`         BIGINT      NOT NULL,
  `paper_id`        BIGINT      NOT NULL,
  `question_no`     INT         NOT NULL COMMENT '题号（与卷面 no 对齐）',
  `question_type`   VARCHAR(32) NOT NULL,
  `stem`            TEXT        NOT NULL COMMENT '题干',
  `options_json`    TEXT        NULL COMMENT '选择题选项 JSON 数组',
  `user_answer`     TEXT        NULL COMMENT '用户作答',
  `correct_answer`  TEXT        NULL COMMENT '标准答案',
  `score`           INT         NOT NULL DEFAULT 0,
  `max_score`       INT         NOT NULL DEFAULT 0,
  `feedback`        TEXT        NULL COMMENT '评语',
  `create_time`     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_mistake_user_time` (`user_id`, `create_time`),
  KEY `idx_mistake_paper` (`paper_id`),
  KEY `idx_mistake_user_paper_qno` (`user_id`, `paper_id`, `question_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='练习室错题';

-- ----------------------------------------------------------------------------- 
-- 文档助教：会话
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_assistant_session`;
CREATE TABLE `tb_assistant_session` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT       NOT NULL,
  `title`       VARCHAR(256) NULL DEFAULT NULL,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_sess_user_time` (`user_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='助教对话会话';

-- ----------------------------------------------------------------------------- 
-- 文档助教：消息
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_assistant_message`;
CREATE TABLE `tb_assistant_message` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `session_id`  BIGINT       NOT NULL,
  `role`        VARCHAR(32)  NOT NULL COMMENT 'system|user|assistant|tool',
  `content`     MEDIUMTEXT   NOT NULL,
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_msg_session` (`session_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='助教会话消息';

-- ----------------------------------------------------------------------------- 
-- 文档助教：文档
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_assistant_document`;
CREATE TABLE `tb_assistant_document` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `user_id`     BIGINT       NOT NULL,
  `file_id`     BIGINT       NOT NULL COMMENT 'tb_file_resource.id',
  `origin_name` VARCHAR(512) NOT NULL,
  `mime_type`   VARCHAR(256) NULL DEFAULT NULL,
  `status`      VARCHAR(32)  NOT NULL DEFAULT 'processing' COMMENT 'processing|ready|failed',
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_adoc_user_time` (`user_id`, `create_time`),
  KEY `idx_adoc_file` (`file_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='助教上传文档';

-- ----------------------------------------------------------------------------- 
-- 文档助教：分块（与 Milvus 向量 id 对齐）
-- ----------------------------------------------------------------------------- 
DROP TABLE IF EXISTS `tb_assistant_chunk`;
CREATE TABLE `tb_assistant_chunk` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT,
  `document_id`        BIGINT       NOT NULL,
  `chunk_index`        INT          NOT NULL,
  `chunk_text`         MEDIUMTEXT   NOT NULL,
  `milvus_collection` VARCHAR(256) NULL DEFAULT NULL,
  `milvus_vector_id`   VARCHAR(512) NULL DEFAULT NULL,
  `create_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_achunk_doc` (`document_id`),
  UNIQUE KEY `uk_achunk_doc_ix` (`document_id`, `chunk_index`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='助教文档分块';

SET FOREIGN_KEY_CHECKS = 1;

-- =============================================================================
-- 说明：
-- 1) 本脚本使用 DROP TABLE IF EXISTS + CREATE，会清空上述表数据；仅适用于全新环境初始化。
-- 2) 业务种子数据（分类、秒杀券等）由应用或运营另行导入。
-- =============================================================================
