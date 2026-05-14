package com.blog.service;

import com.blog.dto.Result;
import com.blog.dto.practice.PracticePaperGradeDTO;

public interface PracticeGradingService {
    Result<Object> gradePaper(PracticePaperGradeDTO dto);
}
