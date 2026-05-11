package com.blog.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("tb_file_resource")
public class FileResource {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String bucket;
    private String objectKey;
    private String originName;
    private String contentType;
    private Long size;
    private String etag;
    private String bizType;
    private Long uploaderId;
    private LocalDateTime createTime;
}
