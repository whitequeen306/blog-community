package com.blog.service.impl.practice;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

@Component
public class CorpusChunkingService {
    private static final int TARGET_CHUNK_SIZE = 700;
    private static final int OVERLAP_SIZE = 120;

    public List<String> chunk(String text) {
        if (!StringUtils.hasText(text)) return List.of();
        List<String> paragraphs = splitParagraphs(text);
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String paragraph : paragraphs) {
            if (current.length() + paragraph.length() + 1 <= TARGET_CHUNK_SIZE) {
                if (current.length() > 0) current.append('\n');
                current.append(paragraph);
                continue;
            }
            if (current.length() > 0) {
                chunks.add(current.toString());
                current = new StringBuilder(takeTail(current.toString(), OVERLAP_SIZE));
            }
            if (paragraph.length() > TARGET_CHUNK_SIZE) {
                chunks.addAll(splitLongParagraph(paragraph));
            } else {
                if (current.length() > 0) current.append('\n');
                current.append(paragraph);
            }
        }
        if (current.length() > 0) chunks.add(current.toString());
        return chunks;
    }

    private List<String> splitParagraphs(String text) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim();
        String[] arr = normalized.split("\n{2,}");
        List<String> out = new ArrayList<>(arr.length);
        for (String row : arr) {
            String p = row.trim();
            if (StringUtils.hasText(p)) out.add(p);
        }
        if (out.isEmpty()) out.add(normalized);
        return out;
    }

    private List<String> splitLongParagraph(String paragraph) {
        List<String> out = new ArrayList<>();
        int start = 0;
        while (start < paragraph.length()) {
            int end = Math.min(paragraph.length(), start + TARGET_CHUNK_SIZE);
            out.add(paragraph.substring(start, end));
            if (end >= paragraph.length()) break;
            start = Math.max(0, end - OVERLAP_SIZE);
        }
        return out;
    }

    private String takeTail(String text, int length) {
        if (!StringUtils.hasText(text) || text.length() <= length) return text;
        return text.substring(text.length() - length);
    }
}
