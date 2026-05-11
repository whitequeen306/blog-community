package com.blog.service;

import com.blog.dto.Result;
import com.blog.dto.practice.PracticeCorpusIngestDTO;

public interface PracticeCorpusService {
    Result<Object> ingest(PracticeCorpusIngestDTO dto);

    Result<Object> ingestBuiltinMarkdown(String title, String markdown);
}
