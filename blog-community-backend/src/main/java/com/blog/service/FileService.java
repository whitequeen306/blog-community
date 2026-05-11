package com.blog.service;

import com.blog.entity.FileResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;

@Service
public interface FileService {
    FileResource uploadFile(MultipartFile file, Long uploaderId, String bizType) throws Exception;

    FileResource uploadBytes(byte[] content, String originName, String contentType, Long uploaderId, String bizType) throws Exception;

    FileResource getFileById(Long fileId);

    InputStream getObjectStream(FileResource fileResource) throws Exception;
}
