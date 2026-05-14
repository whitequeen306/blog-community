package com.blog.entity.assistant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("tb_assistant_document")
public class AssistantDocument {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long fileId;
    private String originName;
    private String mimeType;
    /** processing | ready | failed */
    private String status;
    private LocalDateTime createTime;
}
