package com.blog.service.impl.practice;

import cn.hutool.core.util.StrUtil;
import com.blog.constants.PracticeConstants;
import java.util.LinkedHashMap;
import java.util.Map;

public final class PracticePromptBuilder {

    /**
     * 按题型优先级构造有序的题量映射（供练习室服务端逻辑使用）。
     */
    public static LinkedHashMap<String, Integer> orderedTargets(Map<String, Integer> typeTargets) {
        LinkedHashMap<String, Integer> out = new LinkedHashMap<>();
        for (String t : PracticeConstants.TYPE_PRIORITY) {
            if (typeTargets.containsKey(t)) {
                out.put(t, typeTargets.get(t));
            }
        }
        return out;
    }

    public static String typeLabelCn(String type) {
        if (PracticeConstants.TYPE_CHOICE.equalsIgnoreCase(type)) return "选择题";
        if (PracticeConstants.TYPE_SCENARIO.equalsIgnoreCase(type)) return "情景题";
        if ("judge".equalsIgnoreCase(StrUtil.blankToDefault(type, ""))) return "判断题（历史）";
        return "简答题";
    }

    private PracticePromptBuilder() {}
}
