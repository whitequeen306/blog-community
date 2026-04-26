package com.blog.dto.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleDetailVO extends ArticleCardVO {
    private String content;
    private Boolean following;
    private Boolean canView;
    private Boolean vipLocked;
    private Boolean purchased;
}
