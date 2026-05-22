# Blog 项目总览（Frontend + Backend）

开源学习/自部署用博客社区（练习室 AI 出卷、秒杀、助教 RAG 等）。部署前请阅读 [SECURITY.md](SECURITY.md)，复制 [deploy/.env.example](deploy/.env.example) 为 `deploy/.env` 并填写密钥（**勿提交 `.env`**）。

本仓库包含两个主要子项目：

- 前端：`blog-community`
- 后端：`blog-community-backend`

---

## 目录与职责

### 前端（Vue 3）

- 根目录：`blog-community`
- 技术栈：Vue 3 + Vite + Pinia + Vue Router + Element Plus + Axios + Sass + Marked + highlight.js
- 关键目录：
  - `blog-community/src/views`：页面（首页、详情、热门、关注、发布、登录、个人中心、他人主页、**AI 练习室**、**错题本**、**文档助教（RAG）** 等）
  - `blog-community/src/components`：通用组件（文章卡片、登录弹窗、底部导航、Markdown 编辑器、漂浮热点展示等）
  - `blog-community/src/api`：请求封装与拦截器
  - `blog-community/src/stores`：用户状态（token、VIP 状态等）
  - `blog-community/src/router`：路由与登录守卫

### 后端（Spring Boot）

- 根目录：`blog-community-backend`
- 技术栈：Spring Boot 3 + MyBatis-Plus + MySQL + Redis + Redisson + Sa-Token(JWT) + **Spring AI（DashScope / 阿里云）** + **Spring AI Alibaba Graph（练习室多智能体出题）** + MinIO + **Milvus（可选，文档助教 RAG）** + Hutool
- 关键目录：
  - `blog-community-backend/src/main/java/com/blog/controller`：HTTP 接口入口
  - `blog-community-backend/src/main/java/com/blog/service`：业务接口与实现
  - `blog-community-backend/src/main/java/com/blog/mapper`：数据库访问层
  - `blog-community-backend/src/main/java/com/blog/entity`：实体映射
  - `blog-community-backend/src/main/java/com/blog/config`：鉴权/序列化/Redisson 等配置
  - `blog-community-backend/src/main/resources/lua`：Lua 脚本（秒杀原子扣减）

---

## 启动方式

### 启动后端

1. 打开 `blog-community-backend`（Maven 工程）。
2. 配置运行环境变量（与 `src/main/resources/application.yml` 对应），至少需要：`MYSQL_PASSWORD`、`REDIS_PASSWORD`、`JWT_SECRET_KEY`；若使用 AI 助手还需 `AI_API_KEY`。可选：`MYSQL_HOST`、`MYSQL_PORT`、`MYSQL_DATABASE`、`MYSQL_USERNAME`、`REDIS_HOST`、`REDIS_PORT`、`AI_BASE_URL`、`AI_MODEL`。
3. 在本目录执行 `mvn -DskipTests compile` 后，启动 `com.blog.BlogApplication`（勿在仓库根目录直接 `java` 运行主类）。
4. 默认端口：`8084`。

### 启动前端

1. 进入 `blog-community`
2. 执行 `npm install`
3. 执行 `npm run dev`（`vite.config.js` 已将 `/api` **代理到** `http://localhost:8084`，需先启动后端）

---

## 接口文档位置

- 后端完整接口列表请看：`blog-community-backend/README.md`（已与当前 `controller` 包下路由对齐，含 **文件**、**练习室/错题本**、**文档助教 RAG** 等）。
