package com.blog.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 练习室出题 / 判卷模型档位：默认（原 qwen-plus）与强力（原 qwen3-max）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.practice.models")
public class PracticeModelProperties {

    /** 默认档：选择题、合并、联网检索等（对应 spring.ai.dashscope.chat.options.model）。 */
    private String defaultModel = "qwen3-max";

    /** 强力档：情景/简答专家、终审、AI 判卷。 */
    private String proModel = "deepseek-v4-pro";

    private double proTemperature = 0.35;

    private int proMaxTokens = 6144;

    private double gradeTemperature = 0.2;

    private int gradeMaxTokens = 8192;
}
