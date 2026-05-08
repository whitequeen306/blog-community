# blog-community-backend

Blog Community 后端服务。

## 技术栈

- Java 17
- Spring Boot 3
- MyBatis-Plus
- MySQL
- Redis（Spring Data Redis）
- Redisson
- Sa-Token + JWT
- Spring AI（OpenAI 兼容模型接入）
- Hutool
- Lombok

## 运行方式

1. 使用 IDEA 导入 `blog-community-backend` 为 Maven 项目。
2. 确保 Java 17、MySQL、Redis 可用，并按上文表格配置环境变量。
3. 启动 `com.blog.BlogApplication`。
若命令行出现 **`找不到或无法加载主类 com.blog.BlogApplication`**：说明 **尚未编译** 或 **工作目录不在后端模块**。请先在本目录执行 `mvn -DskipTests compile`，再在 IDE 或命令行从本模块启动；不要用仓库根目录 `D:\Blog` 直接 `java ... com.blog.BlogApplication`（classpath 指向的是后端 `target/classes`）。

**环境变量（与 `application.yml` 占位符一致，不设会导致启动失败或无法连库/AI）：**

| 变量 | 说明 |
|------|------|
| `MYSQL_PASSWORD` | MySQL 密码（必填） |
| `REDIS_PASSWORD` | Redis 密码（若 Redis 未设密码可置空，视部署而定） |
| `JWT_SECRET_KEY` | Sa-Token JWT 密钥（必填） |
| `AI_API_KEY` | 阿里云 DashScope 等兼容 OpenAI 的 API Key（AI 助手必填） |
| `MYSQL_HOST` / `MYSQL_PORT` / `MYSQL_DATABASE` / `MYSQL_USERNAME` | 可选，有默认值 |
| `REDIS_HOST` / `REDIS_PORT` | 可选，有默认值 |
| `AI_BASE_URL` / `AI_MODEL` | 可选，默认 DashScope 兼容模式与 `qwen-plus` |

- 默认端口：`8084`
- 统一响应结构：`Result<T> { code, message, data }`

## 鉴权说明（Sa-Token）

- 大多数 `/api/**` 接口需要登录（`Authorization: Bearer <token>`）。
- **拦截器放行（游客可访问，无需带 token 通过 Sa 拦截器）** 的路径与 `SaTokenConfig` 中 `excludePathPatterns` 一致：
  - `POST /api/user/code`
  - `POST /api/user/login`
  - `POST /api/user/password/forgot`
  - `GET /api/category/list`
  - `GET /api/article/list`
  - `GET /api/article/user/**`（指定用户公开文章列表）
  - `GET /api/article/detail/**`
  - `GET /api/user/profile/**`（他人公开主页信息）
  - `GET /api/hot/authors`
  - `GET /api/seckill/list`
  - `POST /api/chat/stream`（**注意**：该路径在拦截器放行，但 `ChatController` 内会 `StpUtil.checkLogin()`，**实际仍须登录**）

---

## 接口总览（与当前代码一致）

### 1) 用户模块 `/api/user`

1. `POST /api/user/code`
   - 说明：发送登录验证码（测试环境会返回验证码）。
   - 请求体：`CodeDTO`

2. `POST /api/user/login`
   - 说明：手机号 + 验证码/密码登录，返回 token 和用户信息。
   - 请求体：`LoginDTO`

3. `POST /api/user/password/forgot`
   - 说明：忘记密码重置流程（验证码通过后重置密码）。
   - 请求体：`ForgotPasswordDTO`

4. `POST /api/user/password/change`
   - 说明：修改密码（校验旧密码）。
   - 请求体：`ChangePasswordDTO`
   - 鉴权：需要登录

5. `GET /api/user/info`
   - 说明：获取当前登录用户资料（昵称、头像、VIP、统计信息等）。
   - 鉴权：需要登录

6. `GET /api/user/profile/{id}`
   - 说明：获取指定用户公开主页资料（头像、简介、关注状态等）。
   - 鉴权：游客可访问（拦截器放行）

7. `PUT /api/user/info`
   - 说明：更新用户资料（昵称、头像、简介）。
   - 请求体：`UserUpdateDTO`
   - 鉴权：需要登录

8. `GET /api/user/vip/options`
   - 说明：查询 VIP 升级可用优惠方案。
   - 鉴权：需要登录

9. `POST /api/user/vip/upgrade`
   - 说明：提交 VIP 升级（模拟支付成功）。
   - 请求体：`VipUpgradeDTO`（可空）
   - 鉴权：需要登录

10. `GET /api/user/{id}/following?page=&size=`
   - 说明：分页查询指定用户的关注列表。
   - 鉴权：需要登录

11. `GET /api/user/{id}/fans?page=&size=`
   - 说明：分页查询指定用户的粉丝列表。
   - 鉴权：需要登录

### 2) 文章模块 `/api/article`

1. `POST /api/article/publish`
   - 说明：发布文章（支持 public/vip 可见性）。
   - 请求体：`ArticlePublishDTO`
   - 鉴权：需要登录

2. `PUT /api/article/update/{id}`
   - 说明：修改自己的文章。
   - 请求体：`ArticlePublishDTO`
   - 鉴权：需要登录

3. `DELETE /api/article/delete/{id}`
   - 说明：删除自己的文章（逻辑删除）。
   - 鉴权：需要登录

4. `GET /api/article/detail/{id}`
   - 说明：文章详情（含 VIP 访问控制、点赞/关注状态）。
   - 鉴权：游客可访问（VIP 文章按业务规则控制）

5. `GET /api/article/list?categoryId=&page=&size=`
   - 说明：首页分页列表（分类过滤）。
   - 鉴权：游客可访问

6. `GET /api/article/user/{id}?page=&size=`
   - 说明：指定用户主页公开文章分页列表。
   - 鉴权：游客可访问（拦截器放行）

7. `GET /api/article/my?page=&size=`
   - 说明：当前用户发布的文章列表。
   - 鉴权：需要登录

8. `GET /api/article/following?page=&size=`
   - 说明：当前用户关注作者的文章流。
   - 鉴权：需要登录

9. `GET /api/article/purchased?page=&size=`
   - 说明：当前用户已购买文章列表。
   - 鉴权：需要登录

10. `GET /api/article/purchase/options/{id}`
   - 说明：单篇购买前查询本篇价格、标题及当前用户可用优惠券列表（与 VIP 开通页同源秒杀券）。
   - 鉴权：需要登录

11. `POST /api/article/purchase/{id}`
   - 说明：确认支付并购买单篇 VIP 文章阅读权限（模拟支付）；请求体可选 `ArticlePurchaseDTO`：`{ "voucherId": <秒杀券ID> }`，不传则按原价。
   - 鉴权：需要登录

### 3) 分类模块 `/api/category`

1. `GET /api/category/list`
   - 说明：查询分类列表（含“全部”）。
   - 鉴权：游客可访问

### 4) 点赞模块 `/api/like`

1. `POST /api/like/toggle`
   - 说明：点赞/取消点赞切换。
   - 请求体：`{ articleId }`
   - 鉴权：需要登录

### 5) 关注模块 `/api/follow`

1. `POST /api/follow/toggle`
   - 说明：关注/取关切换。
   - 请求体：`{ targetUserId }`
   - 鉴权：需要登录

2. `GET /api/follow/list?page=&size=`
   - 说明：当前登录用户关注作者列表（含代表作等）。
   - 鉴权：需要登录

### 6) 热门模块 `/api/hot`

1. `GET /api/hot/authors?limit=10`
   - 说明：热门作者榜。
   - 鉴权：游客可访问

### 7) 秒杀模块 `/api/seckill`

1. `GET /api/seckill/list`
   - 说明：秒杀券列表（含价格、库存、开始/结束时间）。
   - 鉴权：游客可访问

2. `POST /api/seckill/execute`
   - 说明：秒杀下单请求（Redis+Lua+Stream 异步落库）。
   - 请求体：`{ voucherId }`
   - 鉴权：需要登录

### 8) AI 聊天模块 `/api/chat`

1. `POST /api/chat/stream`（`Content-Type: application/json`，`produces: application/json`，响应为分片文本流式 `Flux<String>`）
   - 说明：AI 聊天流式输出；请求体 `ChatStreamDTO`（可空，可带 `message`、`sessionId`）。
   - 鉴权：Controller 内强制登录

---

## 主要业务特性

- 用户体系：验证码登录、密码找回/修改（密码使用 **BCrypt** 存储与校验）、VIP 升级。
- 内容体系：文章发布、编辑、删除、详情、关注流、用户主页文章列表。
- 权限体系：普通/VIP 文章可见范围与单篇购买逻辑（可叠加秒杀券）。
- 秒杀体系：Lua 原子校验 + Redis Stream 异步落库；启动时可重置秒杀时间窗（便于联调，见 `SeckillServiceImpl`）。
- 缓存体系：文章详情/列表、用户侧栏相关计数等 Redis 缓存；按前缀失效时使用 **SCAN** 批量删除（`RedisKeyCleaner`），避免生产环境使用 `KEYS`。
