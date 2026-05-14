package com.blog.entity.assistant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("tb_assistant_message")
public class AssistantMessage {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long sessionId;
    /** system | user | assistant | tool */
    private String role;
    private String content;
    private LocalDateTime createTime;
}
