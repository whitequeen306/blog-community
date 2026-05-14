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

    /**
     * 删除 MinIO 对象并移除 tb_file_resource 记录；上传者不符时不做任何操作。
     *
     * @return 是否执行了删除
     */
    boolean deleteStoredFileForUploader(Long fileId, Long uploaderId);
}
