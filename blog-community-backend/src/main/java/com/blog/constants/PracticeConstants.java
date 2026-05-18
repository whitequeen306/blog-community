package com.blog.constants;

import java.util.List;
import java.util.Set;

public final class PracticeConstants {
    private PracticeConstants() {}

    public static final String PAPER_STATUS_GENERATING = "generating";
    public static final String PAPER_STATUS_SUCCESS = "success";
    public static final String PAPER_STATUS_FAILED = "failed";

    /** 提交出卷接口即时响应状态（非库表状态） */
    public static final String PAPER_STATUS_QUEUED = "queued";
    /** WebSocket 推送：试卷生成完成 */
    public static final String PAPER_WS_STATUS_COMPLETED = "completed";

    public static final String PAPER_QUEUE_MESSAGE = "试卷已进入生成队列，预计3-5分钟完成";

    /** 库表/API 内部仍用英文 status；展示用中文标签 */
    public static String paperStatusLabel(String status) {
        if (status == null || status.isBlank()) {
            return "—";
        }
        return switch (status) {
            case PAPER_STATUS_GENERATING -> "生成中";
            case PAPER_STATUS_SUCCESS, PAPER_WS_STATUS_COMPLETED -> "已完成";
            case PAPER_STATUS_FAILED -> "失败";
            case PAPER_STATUS_QUEUED -> "排队中";
            default -> status;
        };
    }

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
