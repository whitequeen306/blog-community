package com.blog.websocket;

import com.blog.constants.PracticeConstants;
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
    private String statusLabel;
    private Boolean includeAnswers;
    private String errorMessage;
    /** 出题主题，便于前端展示通知文案 */
    private String topic;

    public static PracticePaperWsPayload ready(Long paperId,
                                               String status,
                                               Boolean includeAnswers,
                                               String errorMessage,
                                               String topic) {
        PracticePaperWsPayload p = new PracticePaperWsPayload();
        p.setType("exam_paper_ready");
        p.setPaperId(paperId);
        p.setStatus(status);
        p.setStatusLabel(PracticeConstants.paperStatusLabel(status));
        p.setIncludeAnswers(includeAnswers);
        p.setErrorMessage(errorMessage);
        p.setTopic(topic);
        return p;
    }
}
