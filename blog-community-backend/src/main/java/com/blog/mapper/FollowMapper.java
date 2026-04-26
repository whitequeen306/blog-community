package com.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blog.entity.Follow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface FollowMapper extends BaseMapper<Follow> {
    /**
     * 统计指定用户关注人数。
     */
    @Select("SELECT COUNT(1) FROM tb_follow WHERE user_id = #{userId} AND is_deleted = 0")
    Integer countFollowingByUserId(@Param("userId") Long userId);

    /**
     * 统计指定用户粉丝人数。
     */
    @Select("SELECT COUNT(1) FROM tb_follow WHERE follow_user_id = #{userId} AND is_deleted = 0")
    Integer countFansByUserId(@Param("userId") Long userId);

    /**
     * 逻辑删除关注关系（取关）。
     */
    @Update("UPDATE tb_follow SET is_deleted = 1 WHERE user_id = #{userId} AND follow_user_id = #{targetUserId} AND is_deleted = 0")
    int logicalDelete(@Param("userId") Long userId, @Param("targetUserId") Long targetUserId);

    /**
     * 恢复历史关注关系。
     */
    @Update("UPDATE tb_follow SET is_deleted = 0, create_time = NOW() WHERE user_id = #{userId} AND follow_user_id = #{targetUserId}")
    int revive(@Param("userId") Long userId, @Param("targetUserId") Long targetUserId);
}
