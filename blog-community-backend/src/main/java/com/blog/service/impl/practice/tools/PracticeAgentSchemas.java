package com.blog.service.impl.practice.tools;

/**
 * 练习室 Agent 工具参数与出题 JSON 的 schema 说明。
 * <p>
 * 写入 {@link org.springframework.ai.graph.agent.ReactAgent} 的 instruction 时须用
 * {@link #QUESTIONS_OUTPUT_HINT} / {@link #WEB_SEARCH_TOOL_USAGE_HINT}（无花括号）；
 * 完整 JSON Schema 仅用于 {@code @Tool} 描述与工具校验报错。
 */
public final class PracticeAgentSchemas {

    private PracticeAgentSchemas() {}

    /** 工具 webSearch 入参 schema（含花括号，勿拼进 Agent instruction）。 */
    public static final String WEB_SEARCH_REQUEST_SCHEMA = """
            {
              "type": "object",
              "additionalProperties": false,
              "required": ["query"],
              "properties": {
                "query": {
                  "type": "string",
                  "minLength": 2,
                  "maxLength": 120,
                  "description": "检索关键词：2-120 字符，须含中文或英文字母，聚焦技术面试/八股/框架版本，勿传空串或纯标点。"
                }
              }
            }
            """;

    /**
     * 写入 {@link org.springframework.ai.tool.annotation.Tool#description()}（须为编译期常量）。
     */
    public static final String WEB_SEARCH_TOOL_DESCRIPTION =
            "webSearch — 联网检索面试/八股/版本类资料（DashScope enable_search）。"
                    + "何时调用：题干涉及时效、高频考点、框架版本，或你不确定事实时。"
                    + "何时勿调：纯逻辑题、与检索无关的代码推演。"
                    + "参数 JSON Schema（必须遵守，否则工具拒绝执行并返回错误说明）："
                    + WEB_SEARCH_REQUEST_SCHEMA;

    /**
     * 拼进 Agent instruction（禁止 JSON 花括号，否则 StringTemplate 报 template string is not valid）。
     */
    public static final String WEB_SEARCH_TOOL_USAGE_HINT = """
            调用 webSearch 时仅传参数 query（字符串）：长度 2～120，须含中文或英文字母；
            勿传空串、纯标点或超长句。非法参数将被工具拒绝并返回说明，请修正后重试。
            """;

    /**
     * 拼进各出题/合并/终审 Agent instruction（禁止 JSON 花括号）。
     */
    public static final String QUESTIONS_OUTPUT_HINT = """
            【输出 JSON 结构 — 必须严格遵守】
            - 根对象仅含键 questions（数组），长度须与任务题量一致
            - questions 每项必须是对象，禁止仅输出题干字符串数组
            - 每题必填：type 取 choice / scenario / short 之一；stem 为题干（不少于 8 字）
            - type=choice：options 恰好 4 条，分别以 A. B. C. D. 开头；answer 为单字母 A～D
            - type=scenario 或 short：禁止出现 options；闭卷卷可无 answer
            - 禁止 Markdown 代码围栏、禁止额外顶层字段
            """;
}
