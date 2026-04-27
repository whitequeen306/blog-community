package com.blog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.blog.dto.Result;
import com.blog.dto.vo.ArticleCardVO;
import com.blog.entity.Article;
import com.blog.entity.Category;
import com.blog.mapper.CategoryMapper;
import com.blog.service.ArticleService;
import com.blog.service.HotService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * AI 助手侧的“数据工具箱”：封装查库、查已有 Service 的逻辑，供 Spring AI 在对话过程中自动调用。
 * <p>
 * <b>与 Spring AI {@code @Tool} 的关系：</b>方法上的 {@link Tool} 注解用于声明工具语义与参数说明。
 * 本项目已在 {@link com.blog.config.ChatClientConfig} 通过 {@code defaultTools(chatTools)} 完成注册，
 * 因此模型可按需自动触发这些方法。
 * </p>
 */
@Component
public class ChatTools {
    private final ArticleService articleService;
    private final HotService hotService;
    private final CategoryMapper categoryMapper;

    /**
     * 注入现有业务 Bean，避免在 AI 层重复写 SQL，保证列表/排序规则与首页、热门接口一致。
     */
    public ChatTools(ArticleService articleService, HotService hotService, CategoryMapper categoryMapper) {
        this.articleService = articleService;
        this.hotService = hotService;
        this.categoryMapper = categoryMapper;
    }

    /**
     * 查询首页“最新文章”场景下的标题列表（按发布时间，不做热度重排）。
     * <p>
     * 实现上复用 {@link ArticleService#list} 的分页列表逻辑，只抽取 {@link ArticleCardVO#getTitle()} 组成字符串列表。
     * </p>
     *
     * @return 固定包含键 {@code titles} 的 Map，值为标题字符串列表；无数据时为 {@code titles: []}
     */
    @Tool(description = "查询首页最新文章标题列表（默认前5），仅返回标题，不按热度排序")
    public Map<String, Object> latestArticles() {
        Result<Object> result = articleService.list(0L, 1L, 5L);
        Object data = result.getData();
        if (data instanceof Map<?, ?> m) {
            Object list = m.get("list");
            if (list instanceof List<?> rows) {
                List<String> titles = rows.stream().map(item -> {
                    if (item instanceof ArticleCardVO vo) {
                        return vo.getTitle() == null ? "" : vo.getTitle();
                    }
                    if (item instanceof Map<?, ?> row) {
                        Object title = row.get("title");
                        return title == null ? "" : String.valueOf(title);
                    }
                    return "";
                }).filter(v -> !v.isBlank()).toList();
                return Map.of("titles", titles);
            }
        }
        return Map.of("titles", List.of());
    }

    /**
     * 查询热门作者榜（按作者名下文章总点赞等业务规则，与 {@link HotService#hotAuthors} 一致）。
     *
     * @return 与热门接口相同的 {@code Result#getData()} 结构（通常为含 {@code list} 的 Map）；失败或异常结构时回退空 list
     */
    @Tool(description = "查询最热门作者榜（默认前5），按作者文章总点赞数降序")
    public Map<String, Object> hotAuthors() {
        Result<Object> result = hotService.hotAuthors(5);
        Object data = result.getData();
        if (data instanceof Map<?, ?> m) {
            @SuppressWarnings("unchecked")
            Map<String, Object> casted = (Map<String, Object>) m;
            return casted;
        }
        return Map.of("list", List.of());
    }

    /**
     * 按点赞数取当前库中“最火的一篇”文章标题（并列时按创建时间再排序，只取一条）。
     *
     * @return Map，键 {@code title}，值为文章标题或占位提示文案
     */
    @Tool(description = "查询最热门的一篇文章标题，按点赞量降序")
    public Map<String, Object> topLikedArticle() {
        Article article = articleService.getOne(new LambdaQueryWrapper<Article>()
                .eq(Article::getIsDeleted, 0)
                .orderByDesc(Article::getLikeCount)
                .orderByDesc(Article::getCreateTime)
                .last("LIMIT 1"));
        if (article == null) return Map.of("title", "暂无文章数据");
        return Map.of(
                "title", article.getTitle() == null ? "" : article.getTitle()
        );
    }

    /**
     * 按点赞数取前 5 篇文章的标题列表（固定 SQL LIMIT 5）。
     *
     * @return 非空标题字符串列表，可能不足 5 条
     */
    @Tool(description = "查询最热门文章标题列表（默认前5），按点赞量降序，仅返回标题")
    public List<String> topLikedArticles() {
        List<Article> list = articleService.list(new LambdaQueryWrapper<Article>()
                .eq(Article::getIsDeleted, 0)
                .orderByDesc(Article::getLikeCount)
                .orderByDesc(Article::getCreateTime)
                .last("LIMIT 5"));
        return list.stream()
                .map(a -> a.getTitle() == null ? "" : a.getTitle())
                .filter(v -> !v.isBlank())
                .toList();
    }

    /**
     * 按阅读量 {@link Article#getReadCount} 降序取前 5 篇标题，用于用户明确问“阅读最多”类问题。
     *
     * @return 标题列表
     */
    @Tool(description = "查询阅读量最高的文章标题列表（默认前5），仅返回标题")
    public List<String> topReadArticles() {
        List<Article> list = articleService.list(new LambdaQueryWrapper<Article>()
                .eq(Article::getIsDeleted, 0)
                .orderByDesc(Article::getReadCount)
                .orderByDesc(Article::getCreateTime)
                .last("LIMIT 5"));
        return list.stream()
                .map(a -> a.getTitle() == null ? "" : a.getTitle())
                .filter(v -> !v.isBlank())
                .toList();
    }

    /**
     * 根据分类名称关键词模糊匹配 {@link Category}，再在匹配到的分类下按点赞取若干篇文章标题。
     * <p>
     * {@code categoryKeyword} 来自意图识别里的 {@code topic} 或问句兜底拆分；{@code limit} 会做 1～10 的安全夹取。
     * </p>
     *
     * @param categoryKeyword 分类名子串，如 “前端”“Java”
     * @param limit           最多返回几篇标题，null 时默认 3
     * @return Map：{@code category} 为匹配到的分类展示名（多个用顿号拼接），{@code titles} 为标题列表
     */
    @Tool(description = "按文章类型推荐文章标题列表（默认3篇），按点赞量降序，仅返回标题")
    public Map<String, Object> recommendByCategory(String categoryKeyword, Integer limit) {
        String keyword = categoryKeyword == null ? "" : categoryKeyword.trim();
        int lim = limit == null ? 3 : Math.max(1, Math.min(10, limit));
        if (keyword.isBlank()) {
            return Map.of("category", "", "titles", List.of());
        }
        List<Category> categories = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .eq(Category::getIsDeleted, 0)
                .like(Category::getName, keyword)
                .orderByAsc(Category::getSort)
                .orderByAsc(Category::getId));
        if (categories.isEmpty()) {
            return Map.of("category", keyword, "titles", List.of());
        }
        List<Long> categoryIds = categories.stream().map(Category::getId).toList();
        String categoryNames = categories.stream().map(Category::getName).distinct().reduce((a, b) -> a + "、" + b).orElse(keyword);
        List<Article> articles = articleService.list(new LambdaQueryWrapper<Article>()
                .eq(Article::getIsDeleted, 0)
                .in(Article::getCategoryId, categoryIds)
                .orderByDesc(Article::getLikeCount)
                .orderByDesc(Article::getCreateTime)
                .last("LIMIT " + lim));
        List<String> titles = new ArrayList<>(articles.stream()
                .map(a -> a.getTitle() == null ? "" : a.getTitle())
                .filter(v -> !v.isBlank())
                .toList());
        return Map.of("category", categoryNames, "titles", titles);
    }

    /**
     * 返回产品静态介绍文案，不涉及数据库；供“你们是做什么的”类意图使用。
     *
     * @return 含名称、功能要点、提示语的 Map，供模型组织成自然语言
     */
    @Tool(description = "返回产品基础说明")
    public Map<String, Object> productIntro() {
        return Map.of(
                "name", "暗房博客社区",
                "features", "文章发布、VIP可见内容、热门作者、秒杀优惠券、VIP开通、AI助手",
                "tips", "如涉及账户和支付类变更，请提示用户在个人中心确认"
        );
    }
}
