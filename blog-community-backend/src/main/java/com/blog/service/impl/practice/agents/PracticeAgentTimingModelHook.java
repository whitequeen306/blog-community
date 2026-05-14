package com.blog.service.impl.practice.agents;

import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.agent.hook.ModelHook;

import java.util.Collections;
import java.util.concurrent.CompletableFuture;

/**
 * 在每次调用底层 ChatModel 前后打点，归入 {@link PracticeAgentTimingRecorder}。
 */
final class PracticeAgentTimingModelHook extends ModelHook {

    private final PracticeAgentTimingRecorder recorder;
    private final String timedAgentKey;

    PracticeAgentTimingModelHook(PracticeAgentTimingRecorder recorder, String timedAgentKey) {
        this.recorder = recorder;
        this.timedAgentKey = timedAgentKey;
    }

    @Override
    public String getName() {
        return "practice_agent_timing_" + timedAgentKey;
    }

    @Override
    public CompletableFuture<java.util.Map<String, Object>> beforeModel(OverAllState state, RunnableConfig config) {
        recorder.markModelCallStart(timedAgentKey);
        return CompletableFuture.completedFuture(Collections.emptyMap());
    }

    @Override
    public CompletableFuture<java.util.Map<String, Object>> afterModel(OverAllState state, RunnableConfig config) {
        recorder.markModelCallEnd(timedAgentKey);
        return CompletableFuture.completedFuture(Collections.emptyMap());
    }
}
