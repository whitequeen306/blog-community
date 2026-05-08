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
- `src/styles`：全局样式与主题
