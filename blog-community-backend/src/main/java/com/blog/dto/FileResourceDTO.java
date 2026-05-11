package com.blog.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FileResourceDTO {
    private Long id;
    private String bucket;
    private String objectKey;
    private String originName;
    private String contentType;
    private Long size;
    private String bizType;
    private Long uploaderId;
    private LocalDateTime createTime;
    private String fileUrl;
}
