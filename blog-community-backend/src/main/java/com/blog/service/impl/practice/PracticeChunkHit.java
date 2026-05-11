package com.blog.service.impl.practice;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PracticeChunkHit {
    private Long chunkId;
    private Long documentId;
    private String content;
    private double score;
}
