package com.blog.entity.practice;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("tb_practice_paper")
public class PracticePaper {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String topic;
    private String difficulty;
    private Integer questionCount;
    private String questionTypes;
    private String status;
    /** 生成时是否为「研读卷」（题目+开放题参考答案）；闭卷自测为 false。与卷面 JSON 是否含选择题机判标答无关。 */
    @TableField("include_answers")
    private Boolean includeAnswers;
    private String paperContent;
    private Long fileId;
    private String errorMessage;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer isDeleted;
}
