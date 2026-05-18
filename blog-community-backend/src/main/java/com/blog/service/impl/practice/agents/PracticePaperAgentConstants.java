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

    /** ReactAgent.name 标识 */
    public static final String AGENT_CHOICE_SPECIALIST = "practice_choice_specialist";
    public static final String AGENT_SCENARIO_SPECIALIST = "practice_scenario_specialist";
    public static final String AGENT_SHORT_SPECIALIST = "practice_short_specialist";
    public static final String AGENT_PAPER_ASSEMBLER = "practice_paper_assembler";
    public static final String AGENT_PAPER_REVIEWER = "practice_paper_reviewer";

    /** 各角色联网搜索增补（拼在 instruction 末尾；工具名 {@code webSearch}） */
    public static final String WEB_SEARCH_CHOICE = """
            【联网与依据】涉及时效、面试题、八股或版本新特性时，必须先调用工具 **webSearch**（关键词要准，如「Java面试八股2025」「Redis高频考点」）。只基于检索摘要出题；无依据不得编造。可选在 answer 后标注 [来源：联网搜索]。
            """;

    public static final String WEB_SEARCH_SHORT = """
            【联网与依据】要点须来自 **webSearch** 检索或题干主题；不足时先检索再写。参考答案分条列出，每点后可选标注 [来源：联网搜索]。
            """;

    public static final String WEB_SEARCH_SCENARIO = """
            【联网与依据】情景宜贴近真实业务，优先用 **webSearch** 检索的最新实践/案例提炼；不足时先检索。stem 或 answer 末尾可选标注 [来源：联网搜索]。
            """;

    public static final String WEB_SEARCH_REVIEWER = """
            【联网审核】遇不确定或时效性知识点必须调用 **webSearch** 核验；无依据或核验不通过的题一律删除；不得放行凭记忆编写的版本/日期类表述。
            """;
}
