package com.blog.service.impl.practice.agents;

import cn.hutool.core.util.StrUtil;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.exception.GraphRunnerException;
import com.blog.config.PracticeModelProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * 单 {@link ReactAgent} 判卷（强力模型，默认 deepseek-v4-pro），无 Parallel/Sequential 编排。
 */
@Service
@Slf4j
public class PracticeGradeReactAgentRunner {

    private static final String AGENT_NAME = "practice_grade_agent";

    /**
     * 系统指令：规则 + 输出 JSON 形态（见需求文档）。
     */
    /**
     * 仅判 scenario / short（选择题已由 Java 服务端机判并已合并分值；勿再输出选择题明细）。
     */
    private static final String GRADING_INSTRUCTION_OPEN_ONLY = """
            【角色】技术面试练习题专职阅卷助手。
            【任务】用户 JSON 中含 openQuestions（仅情景题 scenario 与简答题 short）的标准题与用户作答；选择题已由系统判定，你只负责开放题评分。
            
            【题型与记分】
            1）type=short：比照 referenceAnswer（参考答案）与用户答案的要点重合度；可部分分；单题满分 maxScore 取 8～15 整数。
            2）type=scenario：①理解 ②分析与方案 ③表述；可部分分；单题满分 maxScore 取 15～25 整数，feedback 中简短涵盖三维度。
            
            【一致性】你只输出输入 openQuestions 中每一题的一条 details；questionIndex、type 必须与输入完全一致；questionText 填 stem（可稍作截断勿改义）。userAnswer 从 userAnswers 取可读文本（缺作答可为 ""）；correctAnswer 填 referenceAnswer 摘要。
            【分值】仅针对开放题的 totalScore、maxScore 为各 detail 之和，须与明细一致。score≤maxScore，均为非负整数。
            
            【输出】禁止 Markdown 与围栏；唯一 JSON：totalScore、maxScore、details、summary。summary≤300字中文，开头可顺带一句承认选择题已由系统批改（可参考 choiceOutcome 文案，勿捏造分数）。
            
            【输入键】openQuestions[{questionIndex,type,stem,referenceAnswer}]；userAnswers；choiceOutcome（仅说明用）。
            """;

    private final ChatModel chatModel;
    private final PracticeModelProperties practiceModels;

    public PracticeGradeReactAgentRunner(
            @Qualifier("dashScopeChatModel") ChatModel chatModel,
            PracticeModelProperties practiceModels
    ) {
        this.chatModel = chatModel;
        this.practiceModels = practiceModels;
    }

    public String runGrading(String userMessageJsonPayload) throws GraphRunnerException {
        ReactAgent agent = ReactAgent.builder()
                .name(AGENT_NAME)
                .model(chatModel)
                .chatOptions(DashScopeChatOptions.builder()
                        .model(practiceModels.getProModel())
                        .temperature(Double.valueOf(practiceModels.getGradeTemperature()))
                        .maxToken(Integer.valueOf(practiceModels.getGradeMaxTokens()))
                        .build())
                .instruction(GRADING_INSTRUCTION_OPEN_ONLY)
                .enableLogging(true)
                .build();

        RunnableConfig cfg = RunnableConfig.builder()
                .threadId("practice-grade-" + System.nanoTime())
                .build();

        AssistantMessage msg = agent.call(StrUtil.blankToDefault(userMessageJsonPayload, "{}"), cfg);
        if (msg == null) {
            return "";
        }
        return StrUtil.blankToDefault(msg.getText(), "").trim();
    }
}
