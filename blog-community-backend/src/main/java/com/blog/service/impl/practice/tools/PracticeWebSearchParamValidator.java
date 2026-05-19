package com.blog.service.impl.practice.tools;

import cn.hutool.core.util.StrUtil;

import java.util.regex.Pattern;

/**
 * {@link PracticeWebSearchTools#webSearch} 调用前的入参校验（与 {@link PracticeAgentSchemas#WEB_SEARCH_REQUEST_SCHEMA} 一致）。
 */
public final class PracticeWebSearchParamValidator {

    private static final int MIN_LEN = 2;
    private static final int MAX_LEN = 120;

    /** 至少包含一个中文或英文字母 */
    private static final Pattern HAS_MEANINGFUL_CHAR =
            Pattern.compile(".*[\\p{IsHan}a-zA-Z].*", Pattern.DOTALL);

    private PracticeWebSearchParamValidator() {}

    public record ValidationResult(boolean valid, String normalizedQuery, String errorMessage) {
        public static ValidationResult ok(String query) {
            return new ValidationResult(true, query, null);
        }

        public static ValidationResult fail(String message) {
            return new ValidationResult(false, null, message);
        }
    }

    public static ValidationResult validate(String rawQuery) {
        if (rawQuery == null) {
            return ValidationResult.fail("参数 query 缺失：必须为字符串，见 schema 字段 query。");
        }
        String query = rawQuery.trim();
        if (query.isEmpty()) {
            return ValidationResult.fail("参数 query 为空：长度须 " + MIN_LEN + "-" + MAX_LEN + " 且含中文或英文字母。");
        }
        if (query.length() < MIN_LEN) {
            return ValidationResult.fail("参数 query 过短（当前 " + query.length() + " 字符）：最少 " + MIN_LEN + " 字符。");
        }
        if (query.length() > MAX_LEN) {
            return ValidationResult.fail("参数 query 过长（当前 " + query.length() + " 字符）：最多 " + MAX_LEN + " 字符，请缩短关键词。");
        }
        if (!HAS_MEANINGFUL_CHAR.matcher(query).matches()) {
            return ValidationResult.fail("参数 query 须包含中文或英文字母，不能仅为数字/标点/空白。");
        }
        String collapsed = StrUtil.cleanBlank(query);
        if (collapsed.length() < MIN_LEN) {
            return ValidationResult.fail("参数 query 无效：去空白后不足 " + MIN_LEN + " 字符。");
        }
        return ValidationResult.ok(collapsed.length() <= MAX_LEN ? collapsed : collapsed.substring(0, MAX_LEN));
    }
}
