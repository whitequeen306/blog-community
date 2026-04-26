package com.blog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class LoginDTO {
    @NotBlank
    @Pattern (regexp = "^1[3-9]\\d{9}$", message = "手机号格式错误")
    private String phone;

    /**
     * 验证码登录时必填。
     */
    private String code;

    /**
     * 密码登录时必填（6-32位）。
     */
    private String password;
}
