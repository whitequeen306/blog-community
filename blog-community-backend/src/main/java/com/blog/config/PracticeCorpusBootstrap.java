package com.blog.config;

import com.blog.dto.Result;
import com.blog.service.PracticeCorpusService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
@Slf4j
public class PracticeCorpusBootstrap {
    private static final String BUILTIN_FILE = "KB_ALL.md";
    private static final String BUILTIN_TITLE = "KB_ALL.md";

    private final PracticeCorpusService practiceCorpusService;

    @EventListener(ApplicationReadyEvent.class)
    public void bootstrap() {
        try {
            ClassPathResource resource = new ClassPathResource(BUILTIN_FILE);
            if (!resource.exists()) {
                log.info("[practice-corpus] {} not found, skip bootstrap", BUILTIN_FILE);
                return;
            }
            String markdown;
            try (InputStream is = resource.getInputStream()) {
                markdown = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
            Result<Object> result = practiceCorpusService.ingestBuiltinMarkdown(BUILTIN_TITLE, markdown);
            if (result != null && Integer.valueOf(0).equals(result.getCode())) {
                log.info("[practice-corpus] built-in corpus loaded: {}", BUILTIN_TITLE);
            } else {
                log.warn("[practice-corpus] load built-in corpus failed: {}", result == null ? "null" : result.getMessage());
            }
        } catch (Exception e) {
            log.warn("[practice-corpus] bootstrap failed: {}", e.getMessage());
        }
    }
}
