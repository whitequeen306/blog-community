package com.blog.service.impl.practice.agents;

import cn.hutool.core.util.StrUtil;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.Agent;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.agent.flow.agent.ParallelAgent;
import com.alibaba.cloud.ai.graph.agent.flow.agent.SequentialAgent;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import com.blog.config.PracticeModelProperties;
import com.blog.constants.PracticeConstants;
import com.blog.service.impl.practice.tools.PracticeAgentSchemas;
import com.blog.service.impl.practice.tools.PracticeWebSearchTools;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.AGENT_CHOICE_SPECIALIST;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.AGENT_PAPER_ASSEMBLER;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.AGENT_PAPER_REVIEWER;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.AGENT_SCENARIO_SPECIALIST;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.AGENT_SHORT_SPECIALIST;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.WEB_SEARCH_CHOICE;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.WEB_SEARCH_REVIEWER;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.WEB_SEARCH_SCENARIO;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.WEB_SEARCH_SHORT;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.MERGED_DRAFT_KEY;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.SEQUENTIAL_PIPELINE_NAME;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.OUT_CHOICE;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.OUT_FINAL;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.OUT_SCENARIO;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.OUT_SHORT;
import static com.blog.service.impl.practice.agents.PracticePaperAgentConstants.PARALLEL_FACTORY_NAME;

/**
 * 单层 {@link SequentialAgent}：分部出题（{@link ParallelAgent} 或单一 {@link ReactAgent}）→ 合并 → 终审。
 */
@Service
@Slf4j
public class PracticePaperAgentOrchestrator {

    private final ChatModel chatModel;
    private final PracticeWebSearchTools practiceWebSearchTools;
    private final PracticeModelProperties practiceModels;

    public PracticePaperAgentOrchestrator(
            @Qualifier("dashScopeChatModel") ChatModel chatModel,
            PracticeWebSearchTools practiceWebSearchTools,
            PracticeModelProperties practiceModels
    ) {
        this.chatModel = chatModel;
        this.practiceWebSearchTools = practiceWebSearchTools;
        this.practiceModels = practiceModels;
    }

    /** 占位 user 文案；主题与配额由各节点 instruction 拼装。 */
    private static final String PIPELINE_TRIGGER = """
            【系统】练习室出题流程已触发；主题与配额由各专家指令描述，本条仅为触发输入。
            """;

    private static final String INTERVIEW_SCOPE = """
            【出题取向 — 全员遵守】
            - 风格：技术面试最常见、中高出现频率的知识点。
            - 优先：工程里「经常被问到」「选型与权衡」「线上常见坑」「常见问题排查」「组件正确使用姿势」。
            - 弱化：与工作/面试脱节的 trivia、极低频 JDK/寄存器/OS 边角。
            - 联网：涉及时效、面试题、八股、新特性时，必须调用工具 **webSearch**（DashScope 联网检索），禁止凭记忆臆造。
            %s
            """.formatted(PracticeAgentSchemas.WEB_SEARCH_TOOL_USAGE_HINT.trim());

    /**
     * 执行多智能体流水线，返回最终 JSON 字符串（含 questions）。
     *
     * @param typeTargets 仅包含本题需要的题型配额（choice/scenario/short）。
     */
    public String invokePipeline(Map<String, Integer> typeTargets,
                                 String topic,
                                 String difficulty,
                                 boolean includeAnswers) throws GraphRunnerException {
        int nChoice = quota(typeTargets, PracticeConstants.TYPE_CHOICE);
        int nScenario = quota(typeTargets, PracticeConstants.TYPE_SCENARIO);
        int nShort = quota(typeTargets, PracticeConstants.TYPE_SHORT);
        String diffLabel = difficultyChinese(difficulty);

        log.info(
                "[practice/pipeline] 开始编排 topic={} difficulty={}({}) choice={} scenario={} short={} includeAnswers={}",
                StrUtil.sub(StrUtil.blankToDefault(topic, ""), 0, 80),
                difficulty,
                diffLabel,
                nChoice,
                nScenario,
                nShort,
                includeAnswers
        );

        List<Agent> specialists = new ArrayList<>();
        if (nChoice > 0) {
            specialists.add(buildChoiceExpert(topic, diffLabel, nChoice, includeAnswers));
            log.info("[practice/role] 选择题专家 practice_choice_specialist 已装配，题量={}，模型={}",
                    nChoice, practiceModels.getDefaultModel());
        }
        if (nScenario > 0) {
            specialists.add(buildScenarioExpert(topic, diffLabel, nScenario, includeAnswers));
            log.info("[practice/role] 情景题专家 practice_scenario_specialist 已装配，题量={}，模型={}",
                    nScenario, practiceModels.getProModel());
        }
        if (nShort > 0) {
            specialists.add(buildShortExpert(topic, diffLabel, nShort, includeAnswers));
            log.info("[practice/role] 简答题专家 practice_short_specialist 已装配，题量={}，模型={}",
                    nShort, practiceModels.getProModel());
        }
        if (specialists.isEmpty()) {
            throw new GraphRunnerException("未选择有效题型配额");
        }

        // ParallelAgent 要求 subAgents >= 2；仅单题型时只能顺序执行该专家
        Agent distributionStage;
        if (specialists.size() >= 2) {
            distributionStage = ParallelAgent.builder()
                    .name(PARALLEL_FACTORY_NAME)
                    .description("选择 / 情景 / 简答 专家并行分部命题")
                    .subAgents(List.copyOf(specialists))
                    .maxConcurrency(Integer.valueOf(Math.min(specialists.size(), 3)))
                    .build();
        } else {
            distributionStage = specialists.get(0);
            log.info("[practice/pipeline] 仅单题型专家，跳过 ParallelAgent，直接进入合并链路");
        }

        ReactAgent assembler = buildPaperAssembler(
                topic,
                diffLabel,
                includeAnswers,
                nChoice,
                nScenario,
                nShort,
                quotasPlainSummary(nChoice, nScenario, nShort)
        );
        ReactAgent reviewer = buildReviewer(
                includeAnswers,
                nChoice + nScenario + nShort,
                nChoice,
                nScenario,
                nShort,
                topic,
                quotasPlainSummary(nChoice, nScenario, nShort)
        );

        SequentialAgent pipeline = SequentialAgent.builder()
                .name(SEQUENTIAL_PIPELINE_NAME)
                .description("分部出题 → 出卷合并(" + practiceModels.getDefaultModel() + ") → 终审(" + practiceModels.getProModel() + ")")
                .subAgents(List.of(distributionStage, assembler, reviewer))
                .build();

        RunnableConfig cfg = RunnableConfig.builder()
                .threadId("practice-pipeline-" + System.nanoTime())
                .build();

        log.info(
                "[practice/pipeline] 图已构建 distribution={} sequential={} threadId={}",
                specialists.size() >= 2 ? PARALLEL_FACTORY_NAME : "single_specialist",
                SEQUENTIAL_PIPELINE_NAME,
                cfg.threadId().orElse("?")
        );
        log.info(
                "[practice/role] 顺序链含：分部出题 → practice_paper_assembler（合并，{}）→ practice_paper_reviewer（终审，{}）",
                practiceModels.getDefaultModel(),
                practiceModels.getProModel()
        );

        Optional<OverAllState> outcome = pipeline.invoke(
                StrUtil.blankToDefault(topic, "").trim() + "\n\n" + PIPELINE_TRIGGER,
                cfg
        );
        OverAllState state = outcome.orElseThrow(() -> new GraphRunnerException("编排未返回状态"));

        String fromReviewer = stringifyAgentOutput(state, OUT_FINAL);
        if (!StrUtil.isBlank(fromReviewer)) {
            log.info("[practice/pipeline] 完成，取自终审输出 key={} 长度={}", OUT_FINAL, fromReviewer.length());
            return fromReviewer.trim();
        }
        String fallbackMerged = stringifyAgentOutput(state, MERGED_DRAFT_KEY);
        if (!StrUtil.isBlank(fallbackMerged)) {
            log.warn("[practice/pipeline] 终审智能体输出为空，使用出卷合并结果回退 key={} 长度={}", MERGED_DRAFT_KEY, fallbackMerged.length());
            return fallbackMerged.trim();
        }
        log.error("[practice/pipeline] 终审与合并输出均为空");
        throw new GraphRunnerException("终审与合并输出均为空");
    }

    /**
     * 题型配额说明（禁止出现花括号，避免 Spring StringTemplate 把 JSON 误解析为模板）。
     */
    private static String quotasPlainSummary(int nChoice, int nScenario, int nShort) {
        return "%s=%d,%s=%d,%s=%d".formatted(
                PracticeConstants.TYPE_CHOICE, nChoice,
                PracticeConstants.TYPE_SCENARIO, nScenario,
                PracticeConstants.TYPE_SHORT, nShort
        );
    }

    /** 仅列出本次并行实际存在的 outputKey，避免 includeContents 要求不存在的模板变量。 */
    private static String assemblerStatePlaceholdersCsv(int nChoice, int nScenario, int nShort) {
        List<String> parts = new ArrayList<>(3);
        if (nChoice > 0) {
            parts.add("`{" + OUT_CHOICE + "}`");
        }
        if (nScenario > 0) {
            parts.add("`{" + OUT_SCENARIO + "}`");
        }
        if (nShort > 0) {
            parts.add("`{" + OUT_SHORT + "}`");
        }
        return String.join("、", parts);
    }

    private static String assemblerOrderSentence(int nChoice, int nScenario, int nShort) {
        List<String> seg = new ArrayList<>(3);
        if (nChoice > 0) {
            seg.add("全部 choice（保持片段内顺序）");
        }
        if (nScenario > 0) {
            seg.add("全部 scenario（保持片段内顺序）");
        }
        if (nShort > 0) {
            seg.add("全部 short（保持片段内顺序）");
        }
        return "**顺序**：" + String.join(" → ", seg) + "。";
    }

    private static String assemblerChoiceRuleLine(int nChoice) {
        if (nChoice <= 0) {
            return "3）本题无 choice 分支，合并结果中不得出现 type=choice 的题目。";
        }
        return "3）`choice`：`options` 必须 4 条且分别以 A.-D. 起头。";
    }

    private static int quota(Map<String, Integer> typeTargets, String key) {
        Integer v = typeTargets == null ? null : typeTargets.get(key);
        return v == null ? 0 : Math.max(0, v);
    }

    private static String difficultyChinese(String difficulty) {
        if (PracticeConstants.DIFFICULTY_EASY.equalsIgnoreCase(difficulty)) {
            return "简单";
        }
        if (PracticeConstants.DIFFICULTY_HARD.equalsIgnoreCase(difficulty)) {
            return "困难";
        }
        return "适中";
    }

    private ReactAgent buildChoiceExpert(String topic, String difficultyLabel, int count, boolean includeAnswers) {
        String answerClause = includeAnswers
                ? "必须含 answer 字段：单个大写字母 A/B/C/D。"
                : "必须含 answer 字段（仅单字母 A/B/C/D，供后台机判；勿附文字解析）。";
        String instruction = INTERVIEW_SCOPE + """

                【角色】技术面试专用「选择题」出题专家。
                【任务】主题「%s」，观感难度：%s；输出恰好 **%d** 道 type = **choice** 的单选题。
                【题干】单行优先；紧贴主题与中等常见面试覆盖面。
                【选项】四项，逐项分别以 **A.**、**B.**、**C.**、**D.** 开头。
                【答案规则】%s
                【输出】唯一 JSON：顶层仅含 questions 数组；questions 长度为 %d；禁止 Markdown、代码围栏、前言或后语。
                %s
                %s
                """.formatted(topic, difficultyLabel, count, answerClause, count, WEB_SEARCH_CHOICE,
                PracticeAgentSchemas.QUESTIONS_OUTPUT_HINT.trim());
        return ReactAgent.builder()
                .name(AGENT_CHOICE_SPECIALIST)
                .model(chatModel)
                .description("选择题专家-" + practiceModels.getDefaultModel())
                .instruction(instruction)
                .methodTools(practiceWebSearchTools)
                .outputKey(OUT_CHOICE)
                .enableLogging(true)
                .build();
    }

    private ReactAgent buildScenarioExpert(String topic, String difficultyLabel, int count, boolean includeAnswers) {
        String answerClause = includeAnswers
                ? "必须含 answer：若干句可读要点或小段落作答示范，禁止使用单字母选项答案。"
                : "严禁出现 answer。";
        String instruction = INTERVIEW_SCOPE + """

                【角色】技术面试「情境 / 情景」出题专家（开放式作答，绝非四选一）。
                【任务】主题「%s」，观感难度：%s；恰好 **%d** 道 type = **scenario**。
                stem 中用一两句话交代情境（业务 / 团队协作 / 线上故障语境等），再提出需口头或书面简述的问题。
                【禁止】任何形式的 options / A.-D. 选项；题干里也不要出现显性「选一项」话术。
                【答案规则】%s
                【输出】唯一 JSON，顶层仅含 questions 数组，元素数量为 %d；禁止 Markdown。
                %s
                %s
                """.formatted(topic, difficultyLabel, count, answerClause, count, WEB_SEARCH_SCENARIO,
                PracticeAgentSchemas.QUESTIONS_OUTPUT_HINT.trim());
        return ReactAgent.builder()
                .name(AGENT_SCENARIO_SPECIALIST)
                .model(chatModel)
                .chatOptions(practiceProChatOptions())
                .description("情景-" + practiceModels.getProModel())
                .instruction(instruction)
                .methodTools(practiceWebSearchTools)
                .outputKey(OUT_SCENARIO)
                .enableLogging(true)
                .build();
    }

    private ReactAgent buildShortExpert(String topic, String difficultyLabel, int count, boolean includeAnswers) {
        String answerClause = includeAnswers
                ? "必须含简洁 answer（可多句）。"
                : "不要 answer。";
        String instruction = INTERVIEW_SCOPE + """

                【角色】技术面试「简答题」专家。
                【任务】主题「%s」，观感难度：%s；恰好 **%d** 道 type = **short**。
                不要使用 options；问法贴近真实口述面试。%s
                【输出】唯一 JSON，顶层仅含 questions，数组长度为 %d。禁止 Markdown。
                %s
                %s
                """.formatted(topic, difficultyLabel, count, answerClause, count, WEB_SEARCH_SHORT,
                PracticeAgentSchemas.QUESTIONS_OUTPUT_HINT.trim());
        return ReactAgent.builder()
                .name(AGENT_SHORT_SPECIALIST)
                .model(chatModel)
                .chatOptions(practiceProChatOptions())
                .description("简答-" + practiceModels.getProModel())
                .instruction(instruction)
                .methodTools(practiceWebSearchTools)
                .outputKey(OUT_SHORT)
                .enableLogging(true)
                .build();
    }

    private ReactAgent buildPaperAssembler(
            String topic,
            String difficultyLabel,
            boolean includeAnswers,
            int nChoice,
            int nScenario,
            int nShort,
            String quotas
    ) {
        int total = nChoice + nScenario + nShort;
        String answerHint = includeAnswers
                ? "合并后若含答案：choice 为单字母；scenario/short 为文字要点，严禁把情景题改写为选项题。"
                : "闭卷：`choice` **必须保留** answer（单字母 A–D，供机判）；`scenario`/`short` **不得**含 answer（若碎片中带答案须剥离）。";
        String placeholders = assemblerStatePlaceholdersCsv(nChoice, nScenario, nShort);
        String missingHint = """
                【碎片说明】仅使用「输入片段占位」中列出的状态键对应的模型输出；
                「输入片段占位」未列出的题型表示本题未并行生成该类题目，不得在合并稿中捏造。
                「仅从并行专家返回的 fragments 抽样 questions」，不得臆造配额以外的题型或题量。
                """;
        String orderSentence = assemblerOrderSentence(nChoice, nScenario, nShort);
        String choiceMergeRule = assemblerChoiceRuleLine(nChoice);
        String safeTopicPreview = topic == null ? "" : topic.replace("\"", "'");
        String instruction = INTERVIEW_SCOPE + """

                【角色】出卷合并专家。
                【任务】将分部专家 JSON 汇总为一套完整试卷：根键只允许 questions（题目数组），总题 **%d**；难度观感：%s；主题概要：%s。
                【题量刚性】顶层 questions 数组长度必须与上文「总题」数字完全一致；若各路碎片合计超出必须删至刚好达标。**禁止**习惯性地固定输出 10 道题（除非本题总题数确实为 10）。
                【硬性 quotas】以下配额须严格满足：**%s**；且各 type 计数与下述分项一致——choice=%d，scenario=%d，short=%d。
                【输入片段占位】%s
                %s
                【合并规则】
                1）最终只允许输出顶层 `questions` 数组，键名只允许 questions。
                2）%s
                %s
                4）`scenario`：**禁止** options；仅 stem + （可选 answer）；保持开放式简述/论述风格。
                5）`short`：禁止 options。
                6）丢弃无 type、重复题干或明显占位无效项；不要输出 Markdown。
                
                【%s】
                %s
                """.formatted(
                total,
                difficultyLabel,
                safeTopicPreview,
                quotas.trim(),
                nChoice,
                nScenario,
                nShort,
                placeholders,
                missingHint,
                orderSentence,
                choiceMergeRule,
                answerHint,
                PracticeAgentSchemas.QUESTIONS_OUTPUT_HINT.trim()
        );
        return ReactAgent.builder()
                .name(AGENT_PAPER_ASSEMBLER)
                .model(chatModel)
                .description("出卷合并-" + practiceModels.getDefaultModel())
                .instruction(instruction)
                .outputKey(MERGED_DRAFT_KEY)
                .includeContents(true)
                .enableLogging(true)
                .build();
    }

    private ReactAgent buildReviewer(
            boolean includeAnswers,
            int totalQuestions,
            int nChoice,
            int nScenario,
            int nShort,
            String topic,
            String quotas
    ) {
        String answerClauseReview = includeAnswers
                ? "校对并保留 answer：`choice` 为单字母；`scenario`、`short` 为文字参考答案。"
                : "闭卷：`choice` **保留** answer（单字母 A–D）；**删除** `scenario`/`short` 中的任何 answer。";
        String safeTopicPreview = topic == null ? "" : topic.replace("\"", "'");
        String choiceAuditBullet = nChoice > 0
                ? "`choice`（本题有配额）：如出现则每项须恰好 4 个选项字符串且前缀 A.-D."
                : "本题 `choice`=0：**不得**输出任何 type=choice 的题目。";

        String instruction = INTERVIEW_SCOPE + """

                【角色】试卷终审与规范化专家。
                【输入草稿】占位符：`{draft_questions_merged}`。
                
                【效率与一致性】若合并稿已基本满足下列配额与题型规范，请只在违反处做**最小必要修订**（补缺、删错、改 type/options/answer），避免对全部题干无意义地整段重写，以保留合并专家已对齐的表述。
                
                【硬性配额】主题概要：%s ； quotas=%s ；总题 **%d**；各题型条数必须与 quotas 完全一致。
                【题量刚性】questions 数组长度必须与「总题」一致；多于须删、少于须补。**禁止**无故固定为 10 道题。
                - type 只允许 `choice`、`scenario`、`short`
                %s
                - `scenario`、`short` **禁止** `options`
                
                【%s】
                
                【主题约束】题干需围绕主题「%s」或与其中强关联的高级面试考点；剔除明显偏题或过深冷门 trivia。
                【输出】只输出终审 JSON：顶层仅含 questions，无任何多余文字或 Markdown。
                %s
                %s
                """.formatted(safeTopicPreview, quotas.trim(), totalQuestions, choiceAuditBullet, answerClauseReview,
                safeTopicPreview, WEB_SEARCH_REVIEWER, PracticeAgentSchemas.QUESTIONS_OUTPUT_HINT.trim());

        return ReactAgent.builder()
                .name(AGENT_PAPER_REVIEWER)
                .model(chatModel)
                .chatOptions(practiceProChatOptions())
                .description("终审-" + practiceModels.getProModel())
                .instruction(instruction)
                .methodTools(practiceWebSearchTools)
                .outputKey(OUT_FINAL)
                .includeContents(true)
                .enableLogging(true)
                .build();
    }

    /** 强力档模型（情景/简答/终审）；默认档走 {@link ChatModel} 全局 options。 */
    private DashScopeChatOptions practiceProChatOptions() {
        return DashScopeChatOptions.builder()
                .model(practiceModels.getProModel())
                .temperature(Double.valueOf(practiceModels.getProTemperature()))
                .maxToken(Integer.valueOf(practiceModels.getProMaxTokens()))
                .build();
    }

    private static String stringifyAgentOutput(OverAllState state, String key) {
        return state.value(key)
                .map(PracticePaperAgentOrchestrator::coerceAssistantText)
                .filter(StrUtil::isNotBlank)
                .map(String::trim)
                .orElse("");
    }

    private static String coerceAssistantText(Object raw) {
        if (raw instanceof AssistantMessage assistantMessage) {
            return assistantMessage.getText();
        }
        return raw.toString();
    }
}
