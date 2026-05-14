package com.blog.service.impl.practice.agents;

public final class PracticePaperAgentConstants {
    private PracticePaperAgentConstants() {}

    public static final String PARALLEL_FACTORY_NAME = "practice_parallel_factory";
    /** 单层顺序链：分部出题（Parallel 或单专家）→ 合并 → 终审 */
    public static final String SEQUENTIAL_PIPELINE_NAME = "practice_outer_full_pipeline";

    /** ReactAgent outputs (partial JSON fragments) */
    public static final String OUT_CHOICE = "practice_choice_json";
    public static final String OUT_SCENARIO = "practice_scenario_json";
    public static final String OUT_SHORT = "practice_short_json";

    public static final String MERGED_DRAFT_KEY = "draft_questions_merged";
    public static final String OUT_FINAL = "practice_final_questions_json";

    /** ReactAgent.name 标识（与耗时汇总键名一致） */
    public static final String AGENT_CHOICE_SPECIALIST = "practice_choice_specialist";
    public static final String AGENT_SCENARIO_SPECIALIST = "practice_scenario_specialist";
    public static final String AGENT_SHORT_SPECIALIST = "practice_short_specialist";
    public static final String AGENT_PAPER_ASSEMBLER = "practice_paper_assembler";
    public static final String AGENT_PAPER_REVIEWER = "practice_paper_reviewer";
}
