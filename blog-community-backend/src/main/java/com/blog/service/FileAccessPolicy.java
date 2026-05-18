package com.blog.service;

import cn.dev33.satoken.stp.StpUtil;
import com.blog.entity.FileResource;

import java.util.Objects;
import java.util.Set;

/**
 * 文件流式访问策略：公开资源（封面/头像）可匿名预览；练习卷、助教文档等须登录且为上传者。
 */
public final class FileAccessPolicy {

    private static final Set<String> PUBLIC_PREVIEW_BIZ_TYPES = Set.of(
            "article-cover",
            "user-avatar"
    );

    private FileAccessPolicy() {}

    public static boolean canStream(FileResource resource, boolean forceDownload) {
        if (resource == null) {
            return false;
        }
        String biz = resource.getBizType() == null ? "" : resource.getBizType().trim();
        if (forceDownload) {
            return canAccessPrivate(resource, biz);
        }
        if (PUBLIC_PREVIEW_BIZ_TYPES.contains(biz)) {
            return true;
        }
        return canAccessPrivate(resource, biz);
    }

    private static boolean canAccessPrivate(FileResource resource, String biz) {
        if (!StpUtil.isLogin()) {
            return false;
        }
        long uid = StpUtil.getLoginIdAsLong();
        return Objects.equals(resource.getUploaderId(), uid);
    }
}
