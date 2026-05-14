package com.blog.service.assistant;

import cn.hutool.core.util.StrUtil;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** 词面重合度（Jaccard on 2-gram + 单字），用于向量粗召回后的轻量重排。 */
public final class RagLexicalScorer {
    private static final Pattern NON_TOKEN = Pattern.compile("[\\s\\p{Punct}]+");

    private RagLexicalScorer() {}

    public static double score(String query, String document) {
        if (StrUtil.isBlank(query) || StrUtil.isBlank(document)) {
            return 0;
        }
        String q = query.toLowerCase(Locale.ROOT).trim();
        String d = document.toLowerCase(Locale.ROOT);
        if (d.length() > 2000) {
            d = d.substring(0, 2000);
        }
        Set<String> qg = grams(q);
        Set<String> dg = grams(d);
        if (qg.isEmpty() || dg.isEmpty()) {
            return 0;
        }
        int inter = 0;
        for (String g : qg) {
            if (dg.contains(g)) {
                inter++;
            }
        }
        int uni = qg.size() + dg.size() - inter;
        return uni <= 0 ? 0 : (double) inter / uni;
    }

    private static Set<String> grams(String s) {
        Set<String> set = new HashSet<>();
        String compact = NON_TOKEN.matcher(s).replaceAll(" ").trim();
        for (String w : compact.split("\\s+")) {
            if (w.length() >= 2) {
                set.add(w);
            }
            if (w.length() >= 3) {
                for (int i = 0; i + 2 <= w.length(); i++) {
                    set.add(w.substring(i, i + 2));
                }
            }
        }
        for (int i = 0; i + 1 < s.length() && i < 400; i++) {
            char a = s.charAt(i);
            char b = s.charAt(i + 1);
            if (!Character.isWhitespace(a) && !Character.isWhitespace(b)) {
                set.add("" + a + b);
            }
        }
        return set;
    }
}
