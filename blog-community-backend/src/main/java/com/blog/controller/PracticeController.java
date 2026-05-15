package com.blog.controller;

import com.blog.dto.Result;
import com.blog.dto.practice.PracticeMistakeBatchDeleteDTO;
import com.blog.dto.practice.PracticeMistakeBatchExportDTO;
import com.blog.dto.practice.PracticePaperGradeDTO;
import com.blog.dto.practice.PracticePaperGenerateDTO;
import com.blog.entity.FileResource;
import com.blog.entity.practice.PracticePaper;
import com.blog.service.FileService;
import com.blog.service.PracticeGradingService;
import com.blog.service.PracticeMistakeBookService;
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
    private final FileService fileService;
    private final PracticeGradingService practiceGradingService;
    private final PracticeMistakeBookService practiceMistakeBookService;

    @PostMapping("/papers/generate")
    public Result<Object> generate(@RequestBody @Valid PracticePaperGenerateDTO dto) {
        return practiceService.generatePaper(dto);
    }

    @GetMapping("/papers")
    public Result<Object> list(@RequestParam(required = false, defaultValue = "1") Long page,
                               @RequestParam(required = false, defaultValue = "10") Long size,
                               @RequestParam(required = false) Boolean includeAnswers) {
        return practiceService.listMyPapers(page, size, includeAnswers);
    }

    @GetMapping("/papers/{paperId}")
    public Result<Object> detail(@PathVariable Long paperId) {
        return practiceService.detailMyPaper(paperId);
    }

    @DeleteMapping("/papers/{paperId}")
    public Result<Object> deletePaper(@PathVariable Long paperId) {
        return practiceService.deleteMyPaper(paperId);
    }

    @PostMapping("/grade")
    public Result<Object> grade(@RequestBody @Valid PracticePaperGradeDTO dto) {
        return practiceGradingService.gradePaper(dto);
    }

    @GetMapping("/mistakes")
    public Result<Object> listMistakes(
            @RequestParam(required = false, defaultValue = "1") Long page,
            @RequestParam(required = false, defaultValue = "10") Long size,
            @RequestParam(required = false) Long paperId) {
        return practiceMistakeBookService.pageMyMistakes(page, size, paperId);
    }

    /** 仅包含有错题的试卷，供错题本侧栏「按试卷」分类。 */
    @GetMapping("/mistakes/papers")
    public Result<Object> listMistakePapers() {
        return practiceMistakeBookService.listPapersWithMistakes();
    }

    @GetMapping("/mistakes/download")
    public Result<Object> downloadMistakes(@RequestParam(required = false) Long paperId) {
        try {
            return practiceMistakeBookService.exportMyMistakesMarkdown(paperId);
        } catch (Exception ex) {
            log.error("export mistake book failed uid paperIdFilter={}", paperId, ex);
            return Result.error(500, "导出失败");
        }
    }

    @PostMapping("/mistakes/batch-delete")
    public Result<Object> deleteMistakesBatch(@RequestBody @Valid PracticeMistakeBatchDeleteDTO dto) {
        return practiceMistakeBookService.deleteMyMistakesBatch(dto.getIds());
    }

    @PostMapping("/mistakes/batch-export-md")
    public Result<Object> exportMistakesBatchMd(@RequestBody @Valid PracticeMistakeBatchExportDTO dto) {
        try {
            return practiceMistakeBookService.exportMyMistakesMarkdownByIds(dto.getIds());
        } catch (Exception ex) {
            log.error("batch export mistake md failed", ex);
            return Result.error(500, "导出失败");
        }
    }

    @DeleteMapping("/mistakes/{mistakeId}")
    public Result<Object> deleteMistake(@PathVariable Long mistakeId) {
        return practiceMistakeBookService.deleteMyMistake(mistakeId);
    }

    @GetMapping("/mistakes/{mistakeId}")
    public Result<Object> mistakeDetail(@PathVariable Long mistakeId) {
        return practiceMistakeBookService.getMyMistakeDetail(mistakeId);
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
}
