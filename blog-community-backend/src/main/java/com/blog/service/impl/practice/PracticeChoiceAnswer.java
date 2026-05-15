package com.blog.service.impl.practice;

import cn.hutool.core.util.StrUtil;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 选择题标答 / 用户作答中的 A–D 抽取（机判、错题导出等共用）。
 */
public final class PracticeChoiceAnswer {

    private static final Pattern LETTER_CHOICE = Pattern.compile("\\b([ABCD])\\b", Pattern.CASE_INSENSITIVE);

    private PracticeChoiceAnswer() {}

    /**
     * 从模型或用户输入中抽取单个大写字母 A–D；无法识别时返回空串。
     */
    public static String extractLetter(String raw) {
        if (StrUtil.isBlank(raw)) {
            return "";
        }
        String s = raw.trim().toUpperCase(Locale.ROOT);
        Matcher matcher = LETTER_CHOICE.matcher(s);
        if (matcher.find()) {
            return matcher.group(1).toUpperCase(Locale.ROOT);
        }
        String compact = s.replaceAll("\\s+", "");
        int i = compact.indexOf('（');
        if (i >= 0) {
            int j = compact.indexOf('）', i);
            if (j > i) {
                Matcher inner = LETTER_CHOICE.matcher(compact.substring(i, j));
                if (inner.find()) {
                    return inner.group(1).toUpperCase(Locale.ROOT);
                }
            }
        }
        for (char c : new char[]{'A', 'B', 'C', 'D'}) {
            if (s.indexOf(c) >= 0) {
                return String.valueOf(c);
            }
        }
        return "";
    }
}
