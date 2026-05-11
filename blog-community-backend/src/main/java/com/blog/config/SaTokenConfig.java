package com.blog.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SaTokenConfig implements WebMvcConfigurer {
    /**
     * 注册 Sa-Token 拦截器并声明游客可访问的白名单接口。
     */
    @Override
    public void addInterceptors(@NonNull InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> StpUtil.checkLogin()))
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/user/code",
                        "/api/user/login",
                        "/api/user/password/forgot",
                        "/api/category/list",
                        "/api/article/list",
                        "/api/article/user/**",
                        "/api/article/detail/**",
                        "/api/user/profile/**",
                        "/api/hot/authors",
                        "/api/seckill/list",
                        "/api/chat/stream",
                        "/api/file/preview/**",
                        "/api/file/download/**"
                );
    }
}
