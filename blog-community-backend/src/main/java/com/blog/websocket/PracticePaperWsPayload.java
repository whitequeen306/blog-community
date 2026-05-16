package com.blog.websocket;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PracticePaperWsPayload {
    /** 固定：试卷生成结果通知（不含试卷正文） */
    private String type;
    private Long paperId;
    private String status;
    private Boolean includeAnswers;
    private String errorMessage;

    public static PracticePaperWsPayload ready(Long paperId, String status, Boolean includeAnswers, String errorMessage) {
        return new PracticePaperWsPayload("exam_paper_ready", paperId, status, includeAnswers, errorMessage);
    }
}
