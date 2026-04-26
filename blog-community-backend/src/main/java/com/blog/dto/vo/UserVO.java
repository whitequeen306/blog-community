package com.blog.dto.vo;

import lombok.Data;

@Data
public class UserVO {
    private Long userId;
    private String nickname;
    private String avatar;
    private String intro;
    private Boolean vipStatus;
    private Integer likeCount;
    private Integer followCount;
    private Integer fansCount;
}
