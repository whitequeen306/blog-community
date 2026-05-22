# 开源前自检（维护者）

## 历史密钥

若曾在旧提交中误提交过 DashScope Key，已在本地用 `git filter-repo` 替换为占位符。**请在阿里云控制台轮换该 API Key**，再使用新 Key。

## 勿提交

- `deploy/.env`、根目录 `.env`
- `.cursor/`、`.agents/`、`.opencode/`
- `blog-community-backend/target/`
- 任何含真实 `AI_API_KEY` / `JWT_SECRET_KEY` 的文件

## 强制推送后

历史改写后需 `git push --force` 到远程；协作者需重新 clone。
