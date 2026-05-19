package com.blog.service.impl.practice.tools;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PracticeWebSearchParamValidatorTest {

    @Test
    void acceptsChineseKeyword() {
        var r = PracticeWebSearchParamValidator.validate("Redis 一致性 面试");
        assertTrue(r.valid());
    }

    @Test
    void rejectsBlank() {
        var r = PracticeWebSearchParamValidator.validate("   ");
        assertFalse(r.valid());
    }

    @Test
    void rejectsTooShort() {
        var r = PracticeWebSearchParamValidator.validate("a");
        assertFalse(r.valid());
    }

    @Test
    void rejectsPunctuationOnly() {
        var r = PracticeWebSearchParamValidator.validate("???");
        assertFalse(r.valid());
    }
}
