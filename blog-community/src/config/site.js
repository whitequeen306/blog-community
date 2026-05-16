/**
 * 站点展示配置（落地页等）
 * 如需换号或改文案，直接改本文件常量即可；也可用 VITE_* 覆盖（可选）。
 */

/** 站长 QQ（加入咨询） */
export const CONTACT_QQ = String(import.meta.env.VITE_CONTACT_QQ || '755991743').trim()

/** 落地页主标题 */
export const LANDING_TITLE = String(
  import.meta.env.VITE_LANDING_TITLE || '一页博客 · 社区',
).trim()

/** 落地页副文案：概括本项目能力 */
export const LANDING_SUBLINE = String(
  import.meta.env.VITE_LANDING_SUBLINE ||
    '亮点在「多智能体协作」：ReAct 主 Agent 与知识库工具、向量检索与重排序管线分工接力，把长资料问清楚；辅以 Markdown 社区、VIP 单篇、练习室与错题本，把写稿、刷文、刷题串成一条动线。',
).trim()
