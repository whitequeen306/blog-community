# 项目学习流程图

本目录包含三条核心业务的流程图，便于随时复习。

## 文件说明

| 模块 | draw.io（可编辑） | Mermaid 源码 | 推荐查看方式 |
|------|-------------------|--------------|--------------|
| 优惠券秒杀 | `01-seckill.drawio` | `01-seckill.mmd` | 见下方 |
| AI 练习室 | `02-practice-room.drawio` | `02-practice-room.mmd` | 见下方 |
| RAG 助教 | `03-rag-assistant.drawio` | `03-rag-assistant.mmd` | 见下方 |

流程图由 **drawio MCP**（`@next-ai-drawio/mcp-server`）生成 `.drawio` 源文件。

## 导出为 PNG 图片（三种方式任选）

### 方式 1：draw.io 网站（最稳）

1. 打开 https://app.diagrams.net/
2. **文件 → 打开自 → 设备**，选择本目录下的 `*.drawio`
3. **文件 → 导出为 → PNG**（可调缩放 200% 更清晰）

### 方式 2：本地预览页（Mermaid，无需 draw.io）

用浏览器打开同目录下的 **`index.html`**，三张图会渲染在暗色背景上；可右键另存为图片，或浏览器打印为 PDF。

### 方式 3：drawio MCP 实时预览

在 Cursor 中让助手执行 `start_session` 后，浏览器会打开 `http://localhost:6002`；保持该标签页在前台，再执行 `export_diagram` 导出 PNG（需浏览器标签页处于打开且已加载状态）。

## 对应代码入口

- **秒杀**：`Hot.vue` → `SeckillServiceImpl` → `seckill.lua` → `SeckillOrderConsumer`
- **练习室**：`PracticeRoom.vue` → `PracticeServiceImpl` → `ExamGenerateConsumer` → `PracticePaperAgentOrchestrator`
- **RAG**：`AssistantRag.vue` → `AssistantDocumentService` / `AssistantRagChatService` / `AssistantRagQueryService`
