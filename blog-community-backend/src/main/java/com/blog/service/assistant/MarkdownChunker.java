package com.blog.service.assistant;

import cn.hutool.core.util.StrUtil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Markdown 按<strong>主题</strong>分块：以 ATX 标题（#～######）构成大纲层级，每个块为「从根到当前节的标题路径 + 该节正文」，
 * 直至遇到同级或更高级标题；单独一行的水平线（---）在同主题下切出新段。大块再按空行与长度细分，
 * 且每个子块仍带上完整标题路径，便于向量检索对齐「章节主题」。
 */
public final class MarkdownChunker {

    private static final int TARGET_MAX = 2400;
    private static final int HARD_MAX = 3200;
    private static final int OVERLAP = 120;
    private static final Pattern ATX_HEADING = Pattern.compile("^(#{1,6})\\s+(.+?)\\s*$");
    /** 单独一行的水平线，视为同大纲下的主题分段 */
    private static final Pattern HR_LINE = Pattern.compile("^\\s*(?:-{3,}|\\*{3,}|_{3,})\\s*$");

    private MarkdownChunker() {}

    public static List<String> chunk(String markdown) {
        String raw = StrUtil.blankToDefault(markdown, "").replace("\r\n", "\n");
        String text = raw.trim();
        if (text.isEmpty()) {
            return List.of();
        }
        String[] lineArr = text.split("\n", -1);
        List<String> rawChunks = outlineThematicChunks(lineArr);
        List<String> out = new ArrayList<>();
        for (String c : rawChunks) {
            String s = c.trim();
            if (s.isEmpty()) {
                continue;
            }
            if (s.length() <= TARGET_MAX) {
                out.add(s);
            } else {
                out.addAll(splitLargeThematic(s, TARGET_MAX, HARD_MAX, OVERLAP));
            }
        }
        return out.stream().map(String::trim).filter(x -> !x.isEmpty()).toList();
    }

    private static final class H {
        final int level;
        final String line;

        H(int level, String line) {
            this.level = level;
            this.line = line;
        }
    }

    /**
     * 按大纲层级切主题块：每个块 = 当前栈上全部标题行 + 正文（到下一标题或 HR 为止）。
     */
    private static List<String> outlineThematicChunks(String[] lines) {
        List<String> chunks = new ArrayList<>();
        Deque<H> stack = new ArrayDeque<>();
        StringBuilder preamble = new StringBuilder();
        StringBuilder body = new StringBuilder();
        boolean emittedPreamble = false;

        for (String rawLine : lines) {
            String line = rawLine == null ? "" : rawLine;
            Matcher hm = ATX_HEADING.matcher(line);
            if (hm.matches()) {
                int level = hm.group(1).length();
                if (!emittedPreamble && preamble.length() > 0) {
                    String pre = preamble.toString().trim();
                    if (!pre.isEmpty()) {
                        chunks.add(pre);
                    }
                    preamble.setLength(0);
                    emittedPreamble = true;
                }
                flushBody(stack, body, chunks);
                while (!stack.isEmpty() && stack.peekLast().level >= level) {
                    stack.pollLast();
                }
                stack.addLast(new H(level, line));
                continue;
            }
            if (HR_LINE.matcher(line).matches()) {
                flushBody(stack, body, chunks);
                continue;
            }
            if (stack.isEmpty()) {
                preamble.append(line).append('\n');
            } else {
                body.append(line).append('\n');
            }
        }
        if (!emittedPreamble && preamble.length() > 0) {
            String pre = preamble.toString().trim();
            if (!pre.isEmpty()) {
                chunks.add(pre);
            }
        }
        flushBody(stack, body, chunks);
        return chunks;
    }

    private static void flushBody(Deque<H> stack, StringBuilder body, List<String> chunks) {
        if (stack.isEmpty()) {
            body.setLength(0);
            return;
        }
        String content = body.toString().trim();
        body.setLength(0);
        if (content.isEmpty()) {
            return;
        }
        String path = stack.stream().map(h -> h.line).collect(java.util.stream.Collectors.joining("\n"));
        chunks.add(path + "\n\n" + content);
    }

    /**
     * 超长主题块：在保留「连续 ATX 标题前缀 + 正文」的前提下按段落合并/再切分。
     */
    private static List<String> splitLargeThematic(String full, int targetMax, int hardMax, int overlap) {
        String[] L = full.split("\n", -1);
        int atx = 0;
        while (atx < L.length && ATX_HEADING.matcher(L[atx]).matches()) {
            atx++;
        }
        String pathPrefix = String.join("\n", java.util.Arrays.copyOfRange(L, 0, atx)).trim();
        StringBuilder bodyBuf = new StringBuilder();
        for (int i = atx; i < L.length; i++) {
            if (bodyBuf.length() > 0) {
                bodyBuf.append('\n');
            }
            bodyBuf.append(L[i]);
        }
        String bodyPart = bodyBuf.toString().trim();
        if (pathPrefix.isEmpty()) {
            return hardSlice(full, hardMax, overlap);
        }
        if (bodyPart.isEmpty()) {
            return full.length() <= hardMax ? List.of(full.trim()) : hardSlice(full, hardMax, overlap);
        }
        String[] paras = bodyPart.split("\n\n+");
        List<String> out = new ArrayList<>();
        StringBuilder mergedBody = new StringBuilder();
        for (String rawPara : paras) {
            String p = rawPara.trim();
            if (p.isEmpty()) {
                continue;
            }
            int chunkOverhead = pathPrefix.length() + 2;
            if (mergedBody.length() == 0) {
                mergedBody.append(p);
            } else if (chunkOverhead + mergedBody.length() + 2 + p.length() <= targetMax) {
                mergedBody.append("\n\n").append(p);
            } else {
                out.addAll(sliceThematicChunk(pathPrefix, mergedBody.toString(), hardMax, overlap));
                mergedBody = new StringBuilder(p);
            }
        }
        if (mergedBody.length() > 0) {
            out.addAll(sliceThematicChunk(pathPrefix, mergedBody.toString(), hardMax, overlap));
        }
        return out.isEmpty() ? hardSlice(full, hardMax, overlap) : out;
    }

    private static List<String> sliceThematicChunk(String pathPrefix, String bodyOnly, int hardMax, int overlap) {
        String chunk = pathPrefix + "\n\n" + bodyOnly;
        if (chunk.length() <= hardMax) {
            return List.of(chunk);
        }
        int overhead = pathPrefix.length() + 2;
        int bodyBudget = Math.max(256, hardMax - overhead);
        List<String> bodySlices = hardSlice(bodyOnly, bodyBudget, overlap);
        List<String> res = new ArrayList<>();
        for (String s : bodySlices) {
            res.add(pathPrefix + "\n\n" + s.trim());
        }
        return res;
    }

    private static List<String> hardSlice(String block, int hardMax, int overlap) {
        List<String> out = new ArrayList<>();
        int start = 0;
        while (start < block.length()) {
            int end = Math.min(block.length(), start + hardMax);
            out.add(block.substring(start, end).trim());
            if (end >= block.length()) {
                break;
            }
            start = Math.max(0, end - overlap);
        }
        return out;
    }
}
