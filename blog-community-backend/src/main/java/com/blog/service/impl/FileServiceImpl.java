package com.blog.service.impl;

import com.blog.entity.FileResource;
import com.blog.mapper.FileResourceMapper;
import com.blog.service.FileService;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
public class FileServiceImpl implements FileService {
    private static final long MAX_FILE_SIZE = 20L * 1024 * 1024;
    private static final String DEFAULT_BIZ_TYPE = "general";

    @Autowired
    private MinioClient minioClient;
    @Autowired
    private FileResourceMapper fileResourceMapper;

    @Value ("${minio.bucket-name}")
    private String bucketName;

    @Override
    public FileResource uploadFile(MultipartFile file, Long uploaderId, String bizType) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("上传文件不能为空");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("文件大小不能超过20MB");
        }
        String contentType = StringUtils.hasText(file.getContentType()) ? file.getContentType() : "application/octet-stream";
        String originalFilename = file.getOriginalFilename();
        String objectKey = "uploads/" + UUID.randomUUID().toString().replace("-", "") + getFileExtension(originalFilename);
        minioClient.putObject(
                PutObjectArgs.builder()
                        .bucket(bucketName)
                        .object(objectKey)
                        .stream(file.getInputStream(), file.getSize(), -1)
                        .contentType(contentType)
                        .build()
        );
        FileResource resource = new FileResource();
        resource.setBucket(bucketName);
        resource.setObjectKey(objectKey);
        resource.setOriginName(StringUtils.hasText(originalFilename) ? originalFilename : objectKey);
        resource.setContentType(contentType);
        resource.setSize(file.getSize());
        resource.setBizType(StringUtils.hasText(bizType) ? bizType.trim() : DEFAULT_BIZ_TYPE);
        resource.setUploaderId(uploaderId);
        resource.setCreateTime(LocalDateTime.now());
        fileResourceMapper.insert(resource);
        return resource;
    }

    @Override
    public FileResource uploadBytes(byte[] content, String originName, String contentType, Long uploaderId, String bizType) throws Exception {
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("文件内容不能为空");
        }
        if (content.length > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("文件大小不能超过20MB");
        }
        String finalContentType = StringUtils.hasText(contentType) ? contentType : "application/octet-stream";
        String objectKey = "uploads/" + UUID.randomUUID().toString().replace("-", "") + getFileExtension(originName);
        try (ByteArrayInputStream bais = new ByteArrayInputStream(content)) {
            minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(bucketName)
                            .object(objectKey)
                            .stream(bais, content.length, -1)
                            .contentType(finalContentType)
                            .build()
            );
        }
        FileResource resource = new FileResource();
        resource.setBucket(bucketName);
        resource.setObjectKey(objectKey);
        resource.setOriginName(StringUtils.hasText(originName) ? originName : objectKey);
        resource.setContentType(finalContentType);
        resource.setSize((long) content.length);
        resource.setBizType(StringUtils.hasText(bizType) ? bizType.trim() : DEFAULT_BIZ_TYPE);
        resource.setUploaderId(uploaderId);
        resource.setCreateTime(LocalDateTime.now());
        fileResourceMapper.insert(resource);
        return resource;
    }

    @Override
    public FileResource getFileById(Long fileId) {
        if (fileId == null) return null;
        return fileResourceMapper.selectById(fileId);
    }

    @Override
    public InputStream getObjectStream(FileResource fileResource) throws Exception {
        if (fileResource == null) return null;
        return minioClient.getObject(GetObjectArgs.builder()
                .bucket(fileResource.getBucket())
                .object(fileResource.getObjectKey())
                .build());
    }

    @Override
    public boolean deleteStoredFileForUploader(Long fileId, Long uploaderId) {
        if (fileId == null || uploaderId == null) {
            return false;
        }
        FileResource fr = fileResourceMapper.selectById(fileId);
        if (fr == null || !Objects.equals(fr.getUploaderId(), uploaderId)) {
            return false;
        }
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(fr.getBucket())
                    .object(fr.getObjectKey())
                    .build());
        } catch (Exception e) {
            log.warn("MinIO removeObject failed, continue DB delete: fileId={} key={} msg={}",
                    fileId, fr.getObjectKey(), e.getMessage());
        }
        fileResourceMapper.deleteById(fileId);
        return true;
    }

    private String getFileExtension(String fileName) {
        if (!StringUtils.hasText(fileName) || fileName.lastIndexOf('.') < 0) return "";
        return fileName.substring(fileName.lastIndexOf('.'));
    }
}
