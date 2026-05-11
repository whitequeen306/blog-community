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
    public static final String TYPE_JUDGE = "judge";
    public static final String TYPE_SHORT = "short";
    public static final List<String> TYPE_PRIORITY = List.of(TYPE_CHOICE, TYPE_JUDGE, TYPE_SHORT);
    public static final Set<String> SUPPORTED_TYPES = Set.of(TYPE_CHOICE, TYPE_JUDGE, TYPE_SHORT);
}
