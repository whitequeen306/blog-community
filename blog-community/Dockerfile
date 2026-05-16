# =============================================================================
# blog-community：Vite 构建 → dist → nginx 静态托管（适配 Vue Router history）
# =============================================================================

# --- 构建阶段 ---
FROM node:22-alpine AS builder

WORKDIR /app

COPY package.json package-lock.json ./
RUN npm install && chmod -R +x node_modules/.bin/

COPY . .
RUN npm run build

# --- 运行阶段 ---
FROM nginx:1.27-alpine

COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /app/dist /usr/share/nginx/html

EXPOSE 80

CMD ["nginx", "-g", "daemon off;"]