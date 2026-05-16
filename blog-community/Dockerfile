# =============================================================================
# blog-community：Vite 构建 → dist → nginx 静态托管（适配 Vue Router history）
# 在 docker-compose 中与后端同网络时，将 nginx 配置里的 upstream 主机名
# 改为你的后端服务名（默认 backend:8084，与下方 default.conf 一致）。
# =============================================================================

# --- 构建阶段 ---
FROM node:22-alpine AS builder

WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY . .
RUN npm run build

# --- 运行阶段 ---
FROM nginx:1.27-alpine

RUN apk add --no-cache curl

COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /app/dist /usr/share/nginx/html

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
  CMD curl -sf http://127.0.0.1/ >/dev/null || exit 1

CMD ["nginx", "-g", "daemon off;"]
