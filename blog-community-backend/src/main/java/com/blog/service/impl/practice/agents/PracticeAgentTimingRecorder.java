package com.blog.service.impl.practice.agents;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * 记录各练习室 ReactAgent 单次 {@code ModelHook} 包围的 LLM 调用耗时（毫秒），支持同智能体多轮 reasoning 累加。
 */
public final class PracticeAgentTimingRecorder {

    private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ArrayDeque<Long>> nanoStartStacks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> millisTotals = new ConcurrentHashMap<>();

    private Object lockFor(String agentName) {
        return locks.computeIfAbsent(agentName, k -> new Object());
    }

    void markModelCallStart(String agentName) {
        synchronized (lockFor(agentName)) {
            nanoStartStacks
                    .computeIfAbsent(agentName, k -> new ArrayDeque<>())
                    .push(Long.valueOf(System.nanoTime()));
        }
    }

    void markModelCallEnd(String agentName) {
        synchronized (lockFor(agentName)) {
            Deque<Long> stack = nanoStartStacks.get(agentName);
            if (stack == null || stack.isEmpty()) {
                return;
            }
            long startNanos = stack.pop().longValue();
            long millis = (System.nanoTime() - startNanos) / 1_000_000L;
            millisTotals.computeIfAbsent(agentName, k -> new LongAdder()).add(millis);
        }
    }

    long millisTotal(String agentName) {
        LongAdder adder = millisTotals.get(agentName);
        return adder == null ? 0L : adder.sum();
    }

    /**
     * 日志展示顺序：并行专家（按需）→ 合并 → 终审。
     */
    List<String> presentationOrder(int nChoice, int nScenario, int nShort) {
        List<String> order = new ArrayList<>();
        if (nChoice > 0) {
            order.add(PracticePaperAgentConstants.AGENT_CHOICE_SPECIALIST);
        }
        if (nScenario > 0) {
            order.add(PracticePaperAgentConstants.AGENT_SCENARIO_SPECIALIST);
        }
        if (nShort > 0) {
            order.add(PracticePaperAgentConstants.AGENT_SHORT_SPECIALIST);
        }
        order.add(PracticePaperAgentConstants.AGENT_PAPER_ASSEMBLER);
        order.add(PracticePaperAgentConstants.AGENT_PAPER_REVIEWER);
        return order;
    }

    String formatAgentMillisLine(List<String> agentOrder) {
        StringBuilder sb = new StringBuilder();
        long sumAgents = 0L;
        for (int i = 0; i < agentOrder.size(); i++) {
            if (i > 0) {
                sb.append("; ");
            }
            String name = agentOrder.get(i);
            long ms = millisTotal(name);
            sumAgents += ms;
            sb.append(name).append('=').append(ms).append("ms");
        }
        sb.append("; 智能体LLM耗时合计=").append(sumAgents).append("ms");
        sb.append("（并行专家真实墙钟约为 max，非加总）");
        return sb.toString();
    }
}
