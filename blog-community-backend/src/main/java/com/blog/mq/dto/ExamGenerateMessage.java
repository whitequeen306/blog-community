package com.blog.mq.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExamGenerateMessage implements Serializable {
    private Long paperId;
    private Long userId;
    /** 多题型时各题型数量 JSON，可为 null */
    private String typeCountsJson;
}
