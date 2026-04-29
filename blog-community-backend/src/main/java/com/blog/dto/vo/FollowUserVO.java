package com.blog.dto.vo;

import lombok.Data;

@Data
public class FollowUserVO {
    private Long userId;
    private String nickname;
    private String avatar;
    private String intro;
    private Boolean vipStatus;
    private Boolean following;
}
