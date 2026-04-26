package com.blog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.blog.dto.Result;
import com.blog.dto.vo.CategoryVO;
import com.blog.entity.Category;
import com.blog.mapper.CategoryMapper;
import com.blog.service.CategoryService;
import com.blog.utils.RedisCacheClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.blog.constants.RedisKeyConstants.CACHE_CATEGORY_LIST;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {
    private final CategoryMapper categoryMapper;
    private final RedisCacheClient cache;

    /**
     * 查询分类列表并使用缓存穿透保护。
     */
    @Override
    public Result<Object> listAll() {
        List<CategoryVO> list = cache.queryListWithPassThrough(
                CACHE_CATEGORY_LIST,
    CategoryVO.class,
                Duration.ofHours(2),
                (v) -> {
                    List<Category> rows = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                            .eq(Category::getIsDeleted, 0)
                            .orderByAsc(Category::getSort)
                            .orderByAsc(Category::getId));
                    List<CategoryVO> out = new ArrayList<>(rows.stream().map(c -> new CategoryVO(c.getId(), c.getName())).toList());
                    out.add(0, new CategoryVO(0L, "全部"));
                    return out;
                }
        );
        Map<String, Object> data = new HashMap<>();
        data.put("list", list);
        return Result.ok(data);
    }
}
