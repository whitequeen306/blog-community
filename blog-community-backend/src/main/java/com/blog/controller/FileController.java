package com.blog.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.blog.dto.FileResourceDTO;
import com.blog.dto.Result;
import com.blog.entity.FileResource;
import com.blog.service.FileAccessPolicy;
import com.blog.service.FileService;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Slf4j
@RestController
@RequestMapping("/api/file")
public class FileController {

    @Autowired
    private FileService fileService;

    @PostMapping("/upload")
    public Result<FileResourceDTO> uploadFile(@RequestParam("file") MultipartFile file,
                                              @RequestParam(value = "bizType", required = false) String bizType) {
        try {
            Long userId = StpUtil.getLoginIdAsLong();
            FileResource resource = fileService.uploadFile(file, userId, bizType);
            FileResourceDTO dto = new FileResourceDTO();
            BeanUtils.copyProperties(resource, dto);
            dto.setFileUrl("/api/file/preview/" + resource.getId());
            return Result.ok(dto);
        } catch (IllegalArgumentException e) {
            return Result.fail(e.getMessage());
        } catch (Exception e) {
            log.error("upload file failed", e);
            return Result.error(500, "上传失败");
        }
    }

    @GetMapping("/preview/{fileId}")
    public void previewFile(@PathVariable Long fileId, HttpServletResponse response) {
        streamFile(fileId, response, false);
    }

    @GetMapping("/download/{fileId}")
    public void downloadFile(@PathVariable Long fileId, HttpServletResponse response) {
        streamFile(fileId, response, true);
    }

    @GetMapping("/{fileId}")
    public Result<FileResourceDTO> getFileInfo(@PathVariable Long fileId) {
        FileResource resource = fileService.getFileById(fileId);
        if (resource == null) return Result.error(404, "文件不存在");
        FileResourceDTO dto = new FileResourceDTO();
        BeanUtils.copyProperties(resource, dto);
        dto.setFileUrl("/api/file/preview/" + resource.getId());
        return Result.ok(dto);
    }

    private void streamFile(Long fileId, HttpServletResponse response, boolean forceDownload) {
        try {
            FileResource resource = fileService.getFileById(fileId);
            if (resource == null) {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            if (!FileAccessPolicy.canStream(resource, forceDownload)) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            if (forceDownload) {
                String name = resource.getOriginName() == null ? "download" : resource.getOriginName();
                String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replaceAll("\\+", "%20");
                response.setHeader("Content-Disposition", "attachment; filename=\"" + encoded + "\"");
                response.setContentType("application/octet-stream");
            } else {
                response.setContentType(resource.getContentType() == null ? "application/octet-stream" : resource.getContentType());
                response.setHeader("Cache-Control", "public, max-age=86400");
            }
            try (InputStream is = fileService.getObjectStream(resource);
                 ServletOutputStream os = response.getOutputStream()) {
                if (is == null) {
                    response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }
                byte[] buf = new byte[8192];
                int len;
                while ((len = is.read(buf)) != -1) {
                    os.write(buf, 0, len);
                }
                os.flush();
            }
        } catch (Exception e) {
            log.error("stream file failed, fileId={}", fileId, e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }
}
