package com.blog.entity.practice;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("tb_practice_grade_record")
public class PracticeGradeRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long paperId;
    private String userAnswersJson;
    private String gradingJson;
    private Integer mistakesPersisted;
    private LocalDateTime gradedAt;
}
