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

@Component
public class ChatTools {
    private final ArticleService articleService;
    private final HotService hotService;
    private final CategoryMapper categoryMapper;

    public ChatTools(ArticleService articleService, HotService hotService, CategoryMapper categoryMapper) {
        this.articleService = articleService;
        this.hotService = hotService;
        this.categoryMapper = categoryMapper;
    }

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

    @Tool(description = "返回产品基础说明")
    public Map<String, Object> productIntro() {
        return Map.of(
                "name", "暗房博客社区",
                "features", "文章发布、VIP可见内容、热门作者、秒杀优惠券、VIP开通、AI助手",
                "tips", "如涉及账户和支付类变更，请提示用户在个人中心确认"
        );
    }
}
