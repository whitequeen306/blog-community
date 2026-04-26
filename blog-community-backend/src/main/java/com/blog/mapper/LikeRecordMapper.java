package com.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blog.entity.LikeRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface LikeRecordMapper extends BaseMapper<LikeRecord> {
    /**
     * 恢复历史点赞记录（取消逻辑删除）。
     */
    @Update("UPDATE tb_like_record SET is_deleted = 0, create_time = NOW() WHERE user_id = #{userId} AND article_id = #{articleId}")
    int revive(@Param("userId") Long userId, @Param("articleId") Long articleId);
}
