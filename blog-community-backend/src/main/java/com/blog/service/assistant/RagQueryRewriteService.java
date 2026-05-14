package com.blog.service.assistant;

import cn.hutool.core.util.StrUtil;
import com.blog.config.RagRetrievalProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Query 改写 / 轻量扩展：会话上文拼接 + 标点切分子查询。
 */
@Service
@RequiredArgsConstructor
public class RagQueryRewriteService {

    private static final Pattern SUB_SPLIT = Pattern.compile("[，。；？!！\\n]+");

    private final RagRetrievalProperties retrievalProperties;

    /**
     * @param userQuery      当前用户问句
     * @param historyUserMsg 从早到晚排列的最近几条「仅 user」正文（不含当前句）
     */
    public List<String> buildRetrievalQueries(String userQuery, List<String> historyUserMsg) {
        String q = StrUtil.blankToDefault(userQuery, "").trim();
        Set<String> out = new LinkedHashSet<>();
        if (!q.isEmpty()) {
            out.add(q);
        }
        if (retrievalProperties.isQueryContextRewrite() && historyUserMsg != null && !historyUserMsg.isEmpty()) {
            int n = Math.max(1, retrievalProperties.getHistoryUserTurns());
            List<String> tail = historyUserMsg.size() > n
                    ? historyUserMsg.subList(historyUserMsg.size() - n, historyUserMsg.size())
                    : historyUserMsg;
            StringBuilder ctx = new StringBuilder();
            for (String u : tail) {
                if (StrUtil.isNotBlank(u)) {
                    if (!ctx.isEmpty()) {
                        ctx.append(' ');
                    }
                    ctx.append(u.trim());
                }
            }
            if (!ctx.isEmpty() && StrUtil.isNotBlank(q)) {
                String merged = (ctx + " " + q).trim();
                if (merged.length() > 800) {
                    merged = merged.substring(merged.length() - 800);
                }
                out.add(merged);
            }
        }
        if (retrievalProperties.isSubQueryExpansion() && StrUtil.isNotBlank(q)) {
            String[] parts = SUB_SPLIT.split(q);
            for (String p : parts) {
                String t = p.trim();
                if (t.length() >= 4) {
                    out.add(t);
                }
            }
        }
        return new ArrayList<>(out);
    }

    /** 用于词面重排的「融合查询」：多路 query 拼成一段。 */
    public String fusedLexicalQuery(List<String> queries) {
        if (queries == null || queries.isEmpty()) {
            return "";
        }
        String s = String.join(" ", queries).toLowerCase(Locale.ROOT);
        if (s.length() > 1200) {
            return s.substring(0, 1200);
        }
        return s;
    }
}
