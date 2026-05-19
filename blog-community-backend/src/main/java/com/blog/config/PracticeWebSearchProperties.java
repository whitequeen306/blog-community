package com.blog.config;

import cn.hutool.core.util.StrUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 练习室联网检索：与 {@code spring.ai.dashscope} 共用 API Key / Base URL。
 */
@Component
@RequiredArgsConstructor
public class PracticeWebSearchProperties {

    private final Environment environment;

    public boolean enabled() {
        return Boolean.parseBoolean(
                StrUtil.blankToDefault(environment.getProperty("app.practice.web-search.enabled"), "true")
        );
    }

    public String model() {
        return StrUtil.blankToDefault(
                environment.getProperty("app.practice.web-search.model"),
                StrUtil.blankToDefault(environment.getProperty("spring.ai.dashscope.chat.options.model"), "qwen3-max")
        ).trim();
    }

    public int timeoutSeconds() {
        String raw = environment.getProperty("app.practice.web-search.timeout-seconds", "90");
        try {
            return Math.max(15, Integer.parseInt(raw.trim()));
        } catch (NumberFormatException e) {
            return 90;
        }
    }
}
