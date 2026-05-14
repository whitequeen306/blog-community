package com.blog.constants;

import java.util.List;
import java.util.Set;

public final class PracticeConstants {
    private PracticeConstants() {}

    public static final String PAPER_STATUS_GENERATING = "generating";
    public static final String PAPER_STATUS_SUCCESS = "success";
    public static final String PAPER_STATUS_FAILED = "failed";

    public static final String DIFFICULTY_EASY = "easy";
    public static final String DIFFICULTY_MEDIUM = "medium";
    public static final String DIFFICULTY_HARD = "hard";
    public static final Set<String> SUPPORTED_DIFFICULTIES = Set.of(DIFFICULTY_EASY, DIFFICULTY_MEDIUM, DIFFICULTY_HARD);

    public static final String TYPE_CHOICE = "choice";

    /** 选择题单题满分（由 Java 端机判，与模型无关；总卷面仅开放题由模型分配 maxScore）。 */
    public static final int CHOICE_QUESTION_MAX_SCORE = 10;
    public static final String TYPE_SCENARIO = "scenario";
    public static final String TYPE_SHORT = "short";
    public static final List<String> TYPE_PRIORITY = List.of(TYPE_CHOICE, TYPE_SCENARIO, TYPE_SHORT);
    public static final Set<String> SUPPORTED_TYPES = Set.of(TYPE_CHOICE, TYPE_SCENARIO, TYPE_SHORT);
}
