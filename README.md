# Blog 项目总览（Frontend + Backend）

本仓库包含两个主要子项目：

- 前端：`blog-community`
- 后端：`blog-community-backend`

---

## 目录与职责

### 前端（Vue 3）

- 根目录：`blog-community`
- 技术栈：Vue 3 + Vite + Pinia + Vue Router + Element Plus + Axios + Sass + Marked + highlight.js
- 关键目录：
  - `blog-community/src/views`：页面级文件（首页、详情、热门、发布、个人中心等）
  - `blog-community/src/components`：通用组件（文章卡片、登录弹窗、底部导航等）
  - `blog-community/src/api`：请求封装与拦截器
  - `blog-community/src/stores`：用户状态（token、VIP 状态等）
  - `blog-community/src/router`：路由与登录守卫

### 后端（Spring Boot）

- 根目录：`blog-community-backend`
- 技术栈：Spring Boot 3 + Spring MVC + Spring WebFlux(SSE) + Spring Validation + MyBatis-Plus + MySQL + Redis + Redisson + Sa-Token(JWT) + Spring AI + Hutool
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

1. 打开 `blog-community-backend`（Maven 工程）
2. 配置 `application.yml` 中 MySQL、Redis
3. 启动 `com.blog.BlogApplication`
4. 默认端口：`8084`

### 启动前端

1. 进入 `blog-community`
2. 执行 `npm install`
3. 执行 `npm run dev`

---

## 接口文档位置

- 后端完整接口列表请看：`blog-community-backend/README.md`
- 该文件已与当前 Controller 代码保持一致，包含接口用途与鉴权说明。
