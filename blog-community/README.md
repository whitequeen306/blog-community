# blog-community（前端）

Blog Community 前端应用，基于 Vue 3 + Vite 构建。

## 技术栈

- Vue 3
- Vite
- Vue Router
- Pinia
- Element Plus（含 `@element-plus/icons-vue`）
- Axios
- Sass
- Marked + highlight.js（Markdown 渲染与代码高亮）
- Fontsource（项目字体资源）

## 运行方式

1. 进入前端目录：`blog-community`
2. 安装依赖：`npm install`
3. 启动开发环境：`npm run dev`
4. 生产构建：`npm run build`
5. 预览构建产物：`npm run preview`

## 目录说明

- `src/views`：页面（首页、详情、热门、关注、登录、发布、个人中心、他人主页等）
- `src/components`：通用组件（文章卡片、登录弹窗、底部导航、Markdown 编辑器、AI 助手；首页/热门所用漂浮展示组件亦在此）
- `src/router`：路由与登录守卫
- `src/stores`：Pinia 状态（用户登录态等）
- `src/api`：Axios 封装、鉴权头注入、401 统一处理
- `src/styles`：全局样式与主题（`:root` 设计令牌、Element Plus 暗色适配）

## 开发与接口约定

- **本地代理**：`vite.config.js` 将浏览器请求 **`/api` → `http://localhost:8084`**，与后端 `server.port` 一致；开发时需先启动后端。
- **Axios**：`src/api` 中 `baseURL` 为 `/api`，请求头携带 `Authorization: Bearer <token>`（登录后由 Pinia 写入）。
- **接口清单与鉴权白名单**：以后端 `blog-community-backend/README.md` 为准（含 `/api/user`、`/api/article`、**`/api/file`**、**`/api/practice`**、**`/api/assistant`** 等分组）。

### 前端页面与后端模块对应（便于检索）

| 路由/功能 | 主要调用的 API 前缀 |
|-----------|-------------------|
| 登录 / 个人资料 | `/api/user/**` |
| 首页 / 详情 / 发布 / 个人文章 | `/api/article/**`、`/api/category/list`、`/api/like/toggle` |
| 关注 / 关注流 | `/api/follow/**`、`/api/article/following` |
| 热门 / 秒杀 | `/api/hot/authors`、`/api/seckill/**` |
| 练习室 / 错题本 | `/api/practice/**`；错题导出 Markdown 后通过 `/api/file/download/{fileId}` 下载 |
| 文档助教（RAG） | `/api/assistant/**`；上传为 `multipart/form-data` |
| 通用文件预览 | `/api/file/preview/{fileId}`（白名单，可匿名访问 URL） |
