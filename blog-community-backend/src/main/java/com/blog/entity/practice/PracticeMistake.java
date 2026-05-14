package com.blog.entity.practice;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("tb_practice_mistake")
public class PracticeMistake {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long paperId;
    private Integer questionNo;
    private String questionType;
    private String stem;
    /** 选择题选项 JSON 数组；非选择题一般为空 */
    private String optionsJson;
    private String userAnswer;
    private String correctAnswer;
    private Integer score;
    private Integer maxScore;
    private String feedback;
    private LocalDateTime createTime;
}
