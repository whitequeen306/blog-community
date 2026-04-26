package com.blog.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.blog.service.ChatService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Slf4j
public class ChatServiceImpl implements ChatService {
    private static final String MEMORY_CONVERSATION_ID_KEY = "chat_memory_conversation_id";
    private static final String MEMORY_RESPONSE_SIZE_KEY = "chat_memory_response_size";

    private final ChatClient chatClient;
    private final ChatTools chatTools;

    public ChatServiceImpl(ChatClient blogChatClient, ChatTools chatTools) {
        this.chatClient = blogChatClient;
        this.chatTools = chatTools;
    }

    @Override
    public Flux<ServerSentEvent<String>> stream(String sessionId, String userMessage) {
        String sid = StrUtil.blankToDefault(sessionId, "guest-default");
        String question = StrUtil.blankToDefault(userMessage, "").trim();
        if (StrUtil.isBlank(question)) {
            return Flux.just(event("error", "请输入问题后再发送"));
        }

        log.info("[chat] sid={}, q={}", sid, question);
        return Mono.fromCallable(() -> detectIntent(question))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(intent -> routeByIntent(sid, question, intent))
                .doOnComplete(() -> log.info("[chat] sid={}, done", sid))
                .doOnError(ex -> log.warn("[chat] sid={}, failed: {}", sid, ex.getMessage()))
                .onErrorResume(ChatServiceImpl::chatErrorFlux);
    }

    private Flux<ServerSentEvent<String>> routeByIntent(String sid, String question, Intent intent) {
        if (intent.intent == IntentType.CHAT) {
            return streamNormalChat(sid, question);
        }
        return Mono.fromCallable(() -> invokeTool(intent))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(toolData -> streamToolAnswer(sid, question, intent, toolData));
    }

    private Flux<ServerSentEvent<String>> streamNormalChat(String sid, String question) {
        return chatClient.prompt()
                .user(Objects.requireNonNull(question))
                .advisors(advisor -> advisor
                        .param(MEMORY_CONVERSATION_ID_KEY, Objects.requireNonNull(sid))
                        .param(MEMORY_RESPONSE_SIZE_KEY, 24))
                .stream()
                .content()
                .map(chunk -> event("chunk", chunk))
                .concatWith(Flux.just(event("done", "[DONE]")));
    }

    private Flux<ServerSentEvent<String>> streamToolAnswer(String sid, String question, Intent intent, Object toolData) {
        String toolDataJson = JSONUtil.toJsonStr(Map.of(
                "intent", intent.intent.name().toLowerCase(),
                "limit", intent.limit,
                "topic", intent.topic,
                "data", toolData
        ));
        return chatClient.prompt()
                .system("""
                        你是暗房博客社区智能助手。
                        现在系统已经拿到了实时查询结果，请严格基于这些结果回答，不要编造。
                        规则：
                        1) 如果是文章类结果，只输出标题或标题列表；
                        2) 用户未明确数量时，默认返回1条；
                        3) 回答简洁，中文，先给结果再补充一句说明；
                        4) 若结果为空，明确说“暂无相关数据”。
                        实时结果(JSON)：
                        """ + toolDataJson)
                .user("用户问题：" + question)
                .advisors(advisor -> advisor
                        .param(MEMORY_CONVERSATION_ID_KEY, Objects.requireNonNull(sid))
                        .param(MEMORY_RESPONSE_SIZE_KEY, 24))
                .stream()
                .content()
                .map(chunk -> event("chunk", chunk))
                .concatWith(Flux.just(event("done", "[DONE]")));
    }

    private Intent detectIntent(String question) {
        String result = chatClient.prompt()
                .system("""
                        你是一个“意图分类器”，只输出JSON，不要输出任何额外文字。
                        你必须从用户问题中提炼意图，返回格式：
                        {"intent":"chat|latest_articles|hot_authors|top_liked_article|top_liked_articles|top_read_articles|product_intro|recommend_by_category","limit":1,"topic":""}
                        规则：
                        1) 默认 limit=1；
                        2) 识别“一个/一篇/一个博主/当前最火”等为1；
                        3) 识别“三个/3篇/前5”等具体数量；
                        4) 最新文章 -> latest_articles；
                        5) 热门/最火博主作者 -> hot_authors（按点赞）；
                        6) 热门/最火文章（未提阅读量）-> top_liked_article 或 top_liked_articles（按点赞）；
                        7) 明确提及阅读量/阅读最多 -> top_read_articles；
                        8) 出现“推荐几篇 + 学习方向/类型/主题”-> recommend_by_category，并抽取 topic；
                        9) recommend_by_category 若未给数量，默认 limit=3；
                        10) 产品介绍/这个项目是干嘛 -> product_intro；
                        11) 其它都归类为 chat。
                        """)
                .user(Objects.requireNonNull(question))
                .call()
                .content();
        JSONObject json = JSONUtil.parseObj(StrUtil.blankToDefault(result, "{\"intent\":\"chat\",\"limit\":1}"));
        String intentRaw = StrUtil.blankToDefault(json.getStr("intent"), "chat").trim().toLowerCase();
        String topic = StrUtil.blankToDefault(json.getStr("topic"), "").trim();
        int defaultLimit = "recommend_by_category".equals(intentRaw) ? 3 : 1;
        int limit = Math.max(1, json.getInt("limit", defaultLimit));
        if ("recommend_by_category".equals(intentRaw) && topic.isBlank()) {
            topic = fallbackTopic(question);
        }
        IntentType intentType = switch (intentRaw) {
            case "latest_articles" -> IntentType.LATEST_ARTICLES;
            case "hot_authors" -> IntentType.HOT_AUTHORS;
            case "top_liked_article" -> IntentType.TOP_LIKED_ARTICLE;
            case "top_liked_articles" -> IntentType.TOP_LIKED_ARTICLES;
            case "top_read_articles" -> IntentType.TOP_READ_ARTICLES;
            case "product_intro" -> IntentType.PRODUCT_INTRO;
            case "recommend_by_category" -> IntentType.RECOMMEND_BY_CATEGORY;
            default -> IntentType.CHAT;
        };
        return new Intent(intentType, limit, topic);
    }

    private Object invokeTool(Intent intent) {
        return switch (intent.intent) {
            case LATEST_ARTICLES -> sliceTitles(chatTools.latestArticles(), intent.limit);
            case HOT_AUTHORS -> sliceListInMap(chatTools.hotAuthors(), intent.limit, "list");
            case TOP_LIKED_ARTICLE -> chatTools.topLikedArticle();
            case TOP_LIKED_ARTICLES -> sliceStringList(chatTools.topLikedArticles(), intent.limit);
            case TOP_READ_ARTICLES -> sliceStringList(chatTools.topReadArticles(), intent.limit);
            case PRODUCT_INTRO -> chatTools.productIntro();
            case RECOMMEND_BY_CATEGORY -> chatTools.recommendByCategory(intent.topic, intent.limit);
            case CHAT -> Map.of();
        };
    }

    private static Map<String, Object> sliceTitles(Map<String, Object> map, int limit) {
        Object titles = map.get("titles");
        if (!(titles instanceof List<?> rows)) {
            return map;
        }
        List<String> out = rows.stream().map(String::valueOf).filter(v -> !v.isBlank()).limit(limit).toList();
        return Map.of("titles", out);
    }

    private static Map<String, Object> sliceListInMap(Map<String, Object> map, int limit, String key) {
        Object data = map.get(key);
        if (!(data instanceof List<?> rows)) {
            return map;
        }
        List<Object> out = new ArrayList<>(rows.stream().limit(limit).toList());
        return Map.of(key, out);
    }

    private static List<String> sliceStringList(List<String> list, int limit) {
        return list.stream().filter(v -> !v.isBlank()).limit(limit).toList();
    }

    private static String fallbackTopic(String question) {
        String q = StrUtil.blankToDefault(question, "").trim();
        q = q.replace("我想学习", "")
                .replace("想学习", "")
                .replace("给我推荐", "")
                .replace("推荐", "")
                .replace("几篇文章", "")
                .replace("几篇", "")
                .replace("文章", "")
                .replace("方面", "")
                .replace("相关", "")
                .trim();
        return q;
    }

    private record Intent(IntentType intent, int limit, String topic) {}

    private enum IntentType {
        CHAT,
        LATEST_ARTICLES,
        HOT_AUTHORS,
        TOP_LIKED_ARTICLE,
        TOP_LIKED_ARTICLES,
        TOP_READ_ARTICLES,
        PRODUCT_INTRO,
        RECOMMEND_BY_CATEGORY
    }

    private static Flux<ServerSentEvent<String>> chatErrorFlux(Throwable ex) {
        String message = String.valueOf(ex.getMessage());
        if (message.contains("toolInput cannot be null or empty")
                || message.contains("toolName cannot be null or empty")) {
            return Flux.just(event("error", "AI工具调用异常，请重试或换一种问法"));
        }
        return Flux.just(event("error", "AI服务暂不可用，请稍后重试"));
    }

    private static ServerSentEvent<String> event(String name, String data) {
        return ServerSentEvent.<String>builder()
                .event(Objects.requireNonNull(name))
                .data(data == null ? "" : data)
                .build();
    }
}
