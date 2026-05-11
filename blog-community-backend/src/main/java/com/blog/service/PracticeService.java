package com.blog.service;

import com.blog.dto.Result;
import com.blog.dto.practice.PracticePaperGenerateDTO;

public interface PracticeService {
    Result<Object> generatePaper(PracticePaperGenerateDTO dto);

    Result<Object> listMyPapers(Long page, Long size);

    Result<Object> detailMyPaper(Long paperId);
}
