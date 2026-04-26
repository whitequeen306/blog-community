package com.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blog.entity.Article;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ArticleMapper extends BaseMapper<Article> {
    /**
     * 汇总指定作者全部文章点赞数。
     */
    @Select("SELECT COALESCE(SUM(like_count), 0) FROM tb_article WHERE user_id = #{userId} AND is_deleted = 0")
    Integer sumLikeCountByUserId(@Param("userId") Long userId);
}
