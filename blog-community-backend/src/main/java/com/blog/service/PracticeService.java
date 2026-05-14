package com.blog.service;

import com.blog.dto.Result;
import com.blog.dto.practice.PracticePaperGenerateDTO;
import com.blog.dto.vo.practice.PracticeQuestionVO;

import java.util.List;

public interface PracticeService {
    Result<Object> generatePaper(PracticePaperGenerateDTO dto);

    /**
     * @param includeAnswersFilter {@code true} 仅研读卷；{@code false} 仅闭卷；{@code null} 全部（兼容旧客户端）
     */
    Result<Object> listMyPapers(Long page, Long size, Boolean includeAnswersFilter);

    Result<Object> detailMyPaper(Long paperId);

    Result<Object> deleteMyPaper(Long paperId);

    /**
     * 解析当前登录用户名下指定试卷的题库 JSON（与试卷详情结构一致）。试卷不存在或非本人时返回空列表。
     */
    List<PracticeQuestionVO> loadQuestionsForCurrentUserPaper(Long paperId);
}
