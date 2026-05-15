package com.blog.mapper.practice;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blog.dto.vo.practice.PracticeMistakePaperAggRow;
import com.blog.entity.practice.PracticeMistake;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PracticeMistakeMapper extends BaseMapper<PracticeMistake> {

    @Select("""
            SELECT paper_id AS paperId, COUNT(1) AS mistakeCount, MAX(create_time) AS lastMistakeTime
            FROM tb_practice_mistake
            WHERE user_id = #{userId}
            GROUP BY paper_id
            ORDER BY MAX(create_time) DESC
            """)
    List<PracticeMistakePaperAggRow> aggregateMistakesByPaper(@Param("userId") Long userId);
}
