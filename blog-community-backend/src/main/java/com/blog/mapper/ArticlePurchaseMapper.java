package com.blog.mapper;

import com.blog.dto.vo.ArticlePurchaseRecordVO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ArticlePurchaseMapper {
    /**
     * 判断用户是否已购买指定文章。
     */
    @Select("SELECT COUNT(1) FROM tb_article_purchase WHERE user_id = #{userId} AND article_id = #{articleId} AND is_deleted = 0")
    Integer countPurchased(@Param("userId") Long userId, @Param("articleId") Long articleId);

    /**
     * 创建购买记录（同一用户同一文章幂等）。
     */
    @Insert("""
            INSERT IGNORE INTO tb_article_purchase (id, user_id, article_id, pay_amount, create_time, is_deleted)
            VALUES (#{id}, #{userId}, #{articleId}, #{payAmount}, NOW(), 0)
            """)
    int insertIgnore(@Param("id") Long id,
                     @Param("userId") Long userId,
                     @Param("articleId") Long articleId,
                     @Param("payAmount") Integer payAmount);

    /**
     * 统计用户已购文章总数（仅统计未删除文章）。
     */
    @Select("""
            SELECT COUNT(1)
            FROM tb_article_purchase ap
            JOIN tb_article a ON a.id = ap.article_id AND a.is_deleted = 0
            WHERE ap.user_id = #{userId}
              AND ap.is_deleted = 0
            """)
    Long countPurchasedArticles(@Param("userId") Long userId);

    /**
     * 分页查询用户已购文章记录（按购买时间倒序）。
     */
    @Select("""
            SELECT ap.article_id AS articleId,
                   ap.pay_amount AS payAmount,
                   ap.create_time AS purchasedAt
            FROM tb_article_purchase ap
            JOIN tb_article a ON a.id = ap.article_id AND a.is_deleted = 0
            WHERE ap.user_id = #{userId}
              AND ap.is_deleted = 0
            ORDER BY ap.create_time DESC
            LIMIT #{offset}, #{limit}
            """)
    List<ArticlePurchaseRecordVO> pagePurchasedArticles(@Param("userId") Long userId,
                                                        @Param("offset") Long offset,
                                                        @Param("limit") Long limit);
}
