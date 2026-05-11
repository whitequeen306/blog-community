package com.blog.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.blog.dto.Result;
import com.blog.dto.practice.PracticeCorpusIngestDTO;
import com.blog.dto.practice.PracticePaperGenerateDTO;
import com.blog.entity.FileResource;
import com.blog.entity.practice.PracticePaper;
import com.blog.service.FileService;
import com.blog.service.PracticeCorpusService;
import com.blog.service.PracticeService;
import com.blog.service.impl.PracticeServiceImpl;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/practice")
@RequiredArgsConstructor
@Slf4j
public class PracticeController {
    private final PracticeService practiceService;
    private final PracticeServiceImpl practiceServiceImpl;
    private final PracticeCorpusService practiceCorpusService;
    private final FileService fileService;

    @PostMapping("/papers/generate")
    public Result<Object> generate(@RequestBody @Valid PracticePaperGenerateDTO dto) {
        return practiceService.generatePaper(dto);
    }

    @GetMapping("/papers")
    public Result<Object> list(@RequestParam(required = false, defaultValue = "1") Long page,
                               @RequestParam(required = false, defaultValue = "10") Long size) {
        return practiceService.listMyPapers(page, size);
    }

    @GetMapping("/papers/{paperId}")
    public Result<Object> detail(@PathVariable Long paperId) {
        return practiceService.detailMyPaper(paperId);
    }

    @GetMapping("/papers/{paperId}/download")
    public void download(@PathVariable Long paperId, HttpServletResponse response) {
        try {
            PracticePaper paper = practiceServiceImpl.findOwnPaper(paperId);
            if (paper == null || paper.getFileId() == null) {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            FileResource file = fileService.getFileById(paper.getFileId());
            if (file == null) {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            String originName = file.getOriginName() == null ? ("practice-paper-" + paperId + ".md") : file.getOriginName();
            String encoded = URLEncoder.encode(originName, StandardCharsets.UTF_8).replaceAll("\\+", "%20");
            response.setHeader("Content-Disposition", "attachment; filename=\"" + encoded + "\"");
            response.setContentType("application/octet-stream");
            try (InputStream is = fileService.getObjectStream(file);
                 ServletOutputStream os = response.getOutputStream()) {
                if (is == null) {
                    response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }
                byte[] buf = new byte[8192];
                int len;
                while ((len = is.read(buf)) != -1) os.write(buf, 0, len);
                os.flush();
            }
        } catch (Exception e) {
            log.error("download practice paper failed, paperId={}", paperId, e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping("/corpus/ingest")
    public Result<Object> ingestCorpus(@RequestBody @Valid PracticeCorpusIngestDTO dto) {
        StpUtil.checkLogin();
        return practiceCorpusService.ingest(dto);
    }
}
