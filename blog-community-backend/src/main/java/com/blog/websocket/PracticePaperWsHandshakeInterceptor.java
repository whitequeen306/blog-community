package com.blog.websocket;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

@Component
@Slf4j
public class PracticePaperWsHandshakeInterceptor implements HandshakeInterceptor {

    public static final String ATTR_USER_ID = "userId";

    @Override
    public boolean beforeHandshake(ServerHttpRequest request,
                                   ServerHttpResponse response,
                                   WebSocketHandler wsHandler,
                                   Map<String, Object> attributes) {
        try {
            String token = resolveToken(request);
            if (StrUtil.isBlank(token)) {
                log.warn("WebSocket 握手失败：缺少 token");
                return false;
            }
            Object loginId = StpUtil.getLoginIdByToken(token);
            if (loginId == null && !token.regionMatches(true, 0, "Bearer ", 0, 7)) {
                loginId = StpUtil.getLoginIdByToken("Bearer " + token);
            }
            if (loginId == null) {
                log.warn("WebSocket 握手失败：token 无效");
                return false;
            }
            long userId = Long.parseLong(loginId.toString());
            attributes.put(ATTR_USER_ID, userId);
            return true;
        } catch (Exception e) {
            log.warn("WebSocket 握手失败", e);
            return false;
        }
    }

    @Override
    public void afterHandshake(ServerHttpRequest request,
                               ServerHttpResponse response,
                               WebSocketHandler wsHandler,
                               Exception exception) {
        // no-op
    }

    private static String resolveToken(ServerHttpRequest request) {
        if (request instanceof ServletServerHttpRequest servletRequest) {
            String q = servletRequest.getServletRequest().getParameter("token");
            if (StrUtil.isNotBlank(q)) {
                return stripBearer(q.trim());
            }
            String auth = servletRequest.getServletRequest().getHeader("Authorization");
            if (StrUtil.isNotBlank(auth)) {
                return stripBearer(auth.trim());
            }
        }
        return null;
    }

    private static String stripBearer(String raw) {
        if (raw.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return raw.substring(7).trim();
        }
        return raw;
    }
}
