<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import { CONTACT_QQ, LANDING_SUBLINE, LANDING_TITLE } from '@/config/site'
import { useLandingMotion } from '@/composables/useLandingMotion'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const user = useUserStore()
const landingRoot = ref(null)

useLandingMotion(landingRoot)

function escapeHtml(s) {
  return String(s)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

const MSGBOX_OPTS = {
  customClass: 'darkroom-msgbox',
  dangerouslyUseHTMLString: true,
  confirmButtonText: '复制 QQ 号',
  cancelButtonText: '关闭',
  distinguishCancelAndClose: true,
}

function enterBlog() {
  router.push({ name: 'feed' })
}

function enterPracticeRoom() {
  if (!user.isLogin) {
    router.push({ path: '/login', query: { redirect: '/practice-room' } })
    return
  }
  router.push({ name: 'practiceRoom' })
}

async function openJoin() {
  const safeQq = escapeHtml(CONTACT_QQ)
  const body = `
<div class="darkroom-msgbox-body">
  <p>欢迎私戳交流；添加时请备注 <span class="darkroom-msgbox-em">来自博客首页</span>。</p>
  <p style="margin-top:14px">站长 QQ</p>
  <p class="darkroom-msgbox-code" style="margin-top:6px;font-size:1.25em;">${safeQq}</p>
</div>`
  try {
    await ElMessageBox.confirm(body, '加入我们', MSGBOX_OPTS)
    try {
      await navigator.clipboard.writeText(CONTACT_QQ)
      ElMessage.success('QQ 号已复制到剪贴板')
    } catch {
      ElMessage.info(`请手动复制：${CONTACT_QQ}`)
    }
  } catch {
    /* 关闭或取消 */
  }
}
</script>

<template>
  <div ref="landingRoot" class="landing-root">
    <!-- 全屏氛围层 -->
    <div class="landing-sky" aria-hidden="true">
      <div class="sky-mesh" />
      <div class="sky-ring" />
      <div class="sky-beam" />
      <div class="sky-grid" />
      <div class="sky-glyphs">
        <span>BOOK</span>
        <span>AGENTS</span>
        <span>WRITE</span>
      </div>
      <!-- 巨幅背景：书 + 多机器人合成一幕，居中置于标题后方 -->
      <div class="sky-illus-wrap">
        <div class="illus-mega-scene">
          <svg class="illus-books" viewBox="0 0 180 220" xmlns="http://www.w3.org/2000/svg">
          <defs>
            <linearGradient id="bk-spine" x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" style="stop-color: rgba(25, 179, 165, 0.45)" />
              <stop offset="100%" style="stop-color: rgba(12, 18, 22, 0.85)" />
            </linearGradient>
            <linearGradient id="bk-spine2" x1="0%" y1="0%" x2="0%" y2="100%">
              <stop offset="0%" style="stop-color: rgba(240, 75, 58, 0.35)" />
              <stop offset="100%" style="stop-color: rgba(20, 22, 28, 0.9)" />
            </linearGradient>
          </defs>
          <g class="books-stack" transform="translate(20 30) rotate(-8 70 100)">
            <rect x="0" y="20" width="44" height="160" rx="4" fill="url(#bk-spine)" stroke="rgba(239,231,214,0.2)" />
            <rect x="48" y="0" width="50" height="180" rx="4" fill="url(#bk-spine2)" stroke="rgba(239,231,214,0.18)" />
            <rect x="104" y="35" width="42" height="145" rx="4" fill="rgba(242,196,109,0.12)" stroke="rgba(239,231,214,0.22)" />
            <line x1="8" y1="48" x2="36" y2="48" stroke="rgba(239,231,214,0.15)" stroke-width="1" />
            <line x1="8" y1="62" x2="32" y2="62" stroke="rgba(239,231,214,0.1)" stroke-width="1" />
            <line x1="112" y1="55" x2="138" y2="55" stroke="rgba(239,231,214,0.12)" stroke-width="1" />
          </g>
        </svg>

        <svg class="illus-agents" viewBox="0 0 440 200" xmlns="http://www.w3.org/2000/svg">
          <defs>
            <linearGradient id="bot-body" x1="0%" y1="0%" x2="0%" y2="100%">
              <stop offset="0%" style="stop-color: rgba(25, 179, 165, 0.55)" />
              <stop offset="100%" style="stop-color: rgba(10, 14, 18, 0.95)" />
            </linearGradient>
          </defs>
          <!-- 连线：多向讨论 -->
          <path
            class="agent-link agent-link--dash"
            d="M 88 118 Q 150 70 218 88"
            fill="none"
            stroke="rgba(25, 179, 165, 0.35)"
            stroke-width="2.2"
            stroke-dasharray="8 7"
          />
          <path
            class="agent-link agent-link--dash2"
            d="M 218 118 Q 280 150 352 100"
            fill="none"
            stroke="rgba(242, 196, 109, 0.3)"
            stroke-width="2.2"
            stroke-dasharray="7 8"
          />
          <line x1="218" y1="118" x2="218" y2="145" stroke="rgba(239,231,214,0.12)" stroke-width="1" stroke-dasharray="4 4" />

          <!-- 机器人 A -->
          <g class="robot robot-a" transform="translate(48 72)">
            <rect x="-22" y="-8" width="44" height="52" rx="10" fill="url(#bot-body)" stroke="rgba(239,231,214,0.25)" />
            <circle cx="0" cy="-22" r="16" fill="rgba(16,18,25,0.95)" stroke="rgba(25,179,165,0.5)" />
            <circle cx="-6" cy="-24" r="3" fill="rgba(25,179,165,0.9)" />
            <circle cx="6" cy="-24" r="3" fill="rgba(25,179,165,0.9)" />
            <path d="M -18 -36 L 0 -48 L 18 -36" fill="none" stroke="rgba(242,196,109,0.5)" stroke-width="2" />
            <rect class="bubble bubble-a" x="28" y="-52" width="72" height="34" rx="8" fill="rgba(12,14,18,0.85)" stroke="rgba(25,179,165,0.35)" />
            <circle class="dot d1" cx="46" cy="-35" r="3" fill="rgba(25,179,165,0.85)" />
            <circle class="dot d2" cx="56" cy="-35" r="3" fill="rgba(25,179,165,0.55)" />
            <circle class="dot d3" cx="66" cy="-35" r="3" fill="rgba(25,179,165,0.35)" />
          </g>

          <!-- 机器人 B 中枢 -->
          <g class="robot robot-b" transform="translate(218 78)">
            <rect x="-26" y="0" width="52" height="58" rx="12" fill="rgba(18,20,28,0.92)" stroke="rgba(240,75,58,0.35)" />
            <circle cx="0" cy="-18" r="18" fill="rgba(14,16,22,0.98)" stroke="rgba(240,75,58,0.45)" />
            <rect x="-8" y="-22" width="16" height="6" rx="2" fill="rgba(25,179,165,0.5)" />
            <circle cx="-7" cy="-18" r="2.5" fill="rgba(239,231,214,0.85)" />
            <circle cx="7" cy="-18" r="2.5" fill="rgba(239,231,214,0.85)" />
            <rect class="bubble bubble-b" x="-96" y="-58" width="80" height="36" rx="8" fill="rgba(12,14,18,0.88)" stroke="rgba(240,75,58,0.3)" />
            <text x="-56" y="-34" text-anchor="middle" fill="rgba(239,231,214,0.45)" font-size="10" font-family="system-ui, sans-serif">RAG?</text>
          </g>

          <!-- 机器人 C -->
          <g class="robot robot-c" transform="translate(352 68)">
            <rect x="-20" y="4" width="40" height="48" rx="10" fill="rgba(22,24,32,0.92)" stroke="rgba(242,196,109,0.28)" />
            <circle cx="0" cy="-14" r="14" fill="rgba(16,18,25,0.95)" stroke="rgba(242,196,109,0.4)" />
            <circle cx="-5" cy="-16" r="2.5" fill="rgba(242,196,109,0.85)" />
            <circle cx="5" cy="-16" r="2.5" fill="rgba(242,196,109,0.85)" />
            <rect class="bubble bubble-c" x="-88" y="8" width="76" height="32" rx="8" fill="rgba(12,14,18,0.85)" stroke="rgba(242,196,109,0.28)" />
            <circle class="dot d1" cx="-58" cy="24" r="3" fill="rgba(242,196,109,0.9)" />
            <circle class="dot d2" cx="-48" cy="24" r="3" fill="rgba(242,196,109,0.55)" />
            <circle class="dot d3" cx="-38" cy="24" r="3" fill="rgba(242,196,109,0.35)" />
          </g>
        </svg>
        </div>
      </div>
    </div>

    <!-- 上区：炫酷主视觉 + 站名 -->
    <header class="landing-hero">
      <div class="hero-glow" aria-hidden="true" />
      <div class="hero-inner rise-in">
        <p class="hero-eyebrow">刊首欢迎 · 全站能力一览</p>
        <h1 class="hero-title">
          <span class="hero-title__main">{{ LANDING_TITLE }}</span>
        </h1>
        <p class="hero-lead">{{ LANDING_SUBLINE }}</p>
      </div>
    </header>

    <!-- 中区：橱窗（完整功能介绍） -->
    <section class="landing-showcase" aria-labelledby="showcase-heading">
      <div class="showcase-intro">
        <h2 id="showcase-heading" class="showcase-h2">橱窗</h2>
        <p class="showcase-dek">
          首位为站内亮点：<strong>多智能体协作</strong>（对话主 Agent、工具与检索管线分工接力）；其余为阅读与社区能力。进入博客后对应页面即可实际操作。
        </p>
      </div>

      <div class="showcase-grid">
        <article class="showcase-card card--lab">
          <h3 class="card-h">练习室与多智能体协作</h3>
          <div class="card-body">
            <p>
              <strong>项目亮点：多角色协作，而不是「一句话模型」单打独斗。</strong>知识助手侧采用
              <strong>ReAct 式主 Agent</strong>：先理解你的问题与对话历史，再<strong>按需调用知识库工具</strong>（searchKnowledgeBase）拉取资料片段；工具返回后由主答者整合成中文答复，并可标注 doc / chunk，形成
              <strong>「主 Agent ⟷ 检索工具」</strong>的闭环协作。
            </p>
            <p>
              <strong>检索管线多环节接力</strong>：私有文档入库与切片后，经 <strong>向量库（Milvus）召回</strong>与
              <strong>重排序（rerank）</strong>等步骤筛出更贴题的证据，再交给对话层——像后台有一组「拆书员、索引员、校对员」在接力，最后把结论递到台前。
            </p>
            <p>
              <strong>多轮会话与 Session</strong>：对话按会话归档，支持标题与历史摘录，长讨论不丢上下文；文档状态摘要会注入提示，避免与账号内资料矛盾。
            </p>
            <p>
              <strong>练习室</strong>（登录可用）：按规则<strong>生成练习</strong>、在线作答、提交后<strong>批改 / 评分</strong>；<strong>错题本</strong>沉淀错题，便于二刷（具体菜单以站内为准）。与助手共用登录体系，方便「刷题 ↔ 查资料」切换。
            </p>
          </div>
          <div class="card-lab-cta">
            <span class="card-lab-cta__label">AI练习室</span>
            <button type="button" class="btn-lab-try" @click="enterPracticeRoom">立刻体验</button>
          </div>
        </article>

        <article class="showcase-card card--read">
          <h3 class="card-h">文章与阅读</h3>
          <div class="card-body">
            <p>
              <strong>首页文章流</strong>（进入博客后的默认页）：支持按<strong>分类 Tab</strong>筛选（含「全部」），列表<strong>分页下拉加载</strong>；卡片展示封面、标题、摘要与互动数据，整体按「纸面阅读」排版。
            </p>
            <p>
              <strong>文章详情</strong>：Markdown 渲染正文、作者信息、<strong>点赞</strong>；VIP 可见内容对非 VIP 会引导<strong>按篇购买</strong>（公开/VIP 可见策略在发布端配置）。
            </p>
            <p>
              <strong>发布与编辑</strong>：Markdown 编辑器与实时预览，选择分类，设置<strong>公开 / 仅 VIP 可见</strong>及 VIP 单篇价格；<strong>文章封面</strong>通过上传写入 <strong>MinIO</strong>（服务端文件接口），无需手填外链。
            </p>
          </div>
        </article>

        <article class="showcase-card card--social">
          <h3 class="card-h">社区与账号</h3>
          <div class="card-body">
            <p>
              <strong>账号体系</strong>：手机号 <strong>验证码登录</strong>或<strong>密码登录</strong>，支持<strong>忘记密码</strong>重置；登录态全局保持，未登录访问受限页面会跳转登录并带回跳地址。
            </p>
            <p>
              <strong>个人中心</strong>：查看并编辑<strong>昵称、简介</strong>；<strong>头像</strong>同样支持本地上传至 MinIO；<strong>修改密码</strong>；展示获赞、关注、粉丝数；<strong>我的文章</strong>与<strong>已购 VIP 文章</strong>列表；升级 VIP 时可使用站内<strong>优惠券 / 秒杀券</strong>等营销能力（以实际活动为准）。
            </p>
            <p>
              <strong>社区动线</strong>：<strong>关注 / 取关</strong>作者、<strong>关注流</strong>阅读已关注作者的新文、<strong>热门</strong>榜单发现内容；任意作者支持<strong>用户主页</strong>查看其公开信息与 TA 的文章列表。
            </p>
          </div>
        </article>
      </div>
    </section>

    <!-- 中下区：主操作 -->
    <section class="landing-cta" aria-label="进入站点">
      <div class="cta-line" aria-hidden="true" />
      <p class="cta-hint">从这里进入正文流；本页不预加载文章接口。</p>
      <div class="cta-buttons">
        <button type="button" class="btn-primary" @click="enterBlog">
          <span class="btn-primary__glow" aria-hidden="true" />
          <span class="btn-primary__text">进入博客</span>
        </button>
        <button type="button" class="btn-secondary" @click="openJoin">加入我们</button>
      </div>
    </section>
  </div>
</template>

<style scoped lang="scss">
/* 脱离全局 .page 的窄版与底栏留白：本页全屏编排 */
.landing-root {
  position: relative;
  z-index: 1;
  min-height: 100svh;
  width: 100%;
  max-width: none;
  margin: 0;
  padding: 0;
  overflow-x: hidden;
  box-sizing: border-box;
}

/* GSAP 接管动效后，关闭高成本 CSS 无限动画（gsap-performance） */
.landing-root .sky-ring,
.landing-root .sky-beam,
.landing-root .illus-mega-scene,
.landing-root .agent-link--dash,
.landing-root .agent-link--dash2,
.landing-root .bubble-a,
.landing-root .bubble-b,
.landing-root .bubble-c,
.landing-root .sky-glyphs span,
.landing-root .btn-primary__glow,
.landing-root .hero-title__main {
  animation: none !important;
}

.landing-root .hero-glow,
.landing-root .sky-mesh,
.landing-root .showcase-card,
.landing-root .cta-buttons {
  will-change: transform, opacity;
}

@media (prefers-reduced-motion: reduce) {
  .landing-root .hero-glow,
  .landing-root .sky-mesh,
  .landing-root .showcase-card,
  .landing-root .cta-buttons {
    will-change: auto;
  }
}

.landing-sky {
  position: fixed;
  inset: 0;
  z-index: 0;
  pointer-events: none;
  overflow: hidden;
}

.sky-mesh {
  position: absolute;
  inset: -30%;
  background:
    radial-gradient(ellipse 80% 50% at 20% 15%, rgba(25, 179, 165, 0.22), transparent 55%),
    radial-gradient(ellipse 70% 55% at 85% 25%, rgba(240, 75, 58, 0.18), transparent 50%),
    radial-gradient(ellipse 60% 40% at 50% 90%, rgba(242, 196, 109, 0.08), transparent 45%);
  animation: mesh-breathe 16s ease-in-out infinite alternate;
}

@keyframes mesh-breathe {
  from {
    transform: scale(1) translate(0, 0);
    opacity: 0.85;
  }
  to {
    transform: scale(1.06) translate(-2%, 1%);
    opacity: 1;
  }
}

.sky-ring {
  position: absolute;
  left: 50%;
  top: min(18vh, 160px);
  width: min(120vw, 1400px);
  height: min(120vw, 1400px);
  transform: translate(-50%, -50%);
  border-radius: 50%;
  background: conic-gradient(from 0deg, transparent 0deg, rgba(25, 179, 165, 0.12) 80deg, transparent 160deg, rgba(240, 75, 58, 0.1) 240deg, transparent 320deg);
  animation: ring-spin 48s linear infinite;
  mask-image: radial-gradient(circle, transparent 42%, black 44%, black 48%, transparent 52%);
  opacity: 0.65;
}

@keyframes ring-spin {
  to {
    transform: translate(-50%, -50%) rotate(360deg);
  }
}

.sky-beam {
  position: absolute;
  left: -20%;
  top: 0;
  width: 45%;
  height: 120%;
  background: linear-gradient(105deg, transparent 0%, rgba(255, 255, 255, 0.04) 45%, transparent 70%);
  animation: beam-sweep 9s ease-in-out infinite;
  transform: skewX(-12deg);
}

@keyframes beam-sweep {
  0%,
  100% {
    transform: skewX(-12deg) translateX(-10%);
    opacity: 0.35;
  }
  50% {
    transform: skewX(-12deg) translateX(80%);
    opacity: 0.75;
  }
}

.sky-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(239, 231, 214, 0.035) 1px, transparent 1px),
    linear-gradient(90deg, rgba(239, 231, 214, 0.03) 1px, transparent 1px);
  background-size: 64px 64px;
  mask-image: radial-gradient(ellipse 85% 70% at 50% 35%, black 0%, transparent 72%);
  opacity: 0.5;
}

/* 巨幅居中背景幕：书 + 机器人合成一幕，叠在标题后方（非左右小挂件） */
.sky-illus-wrap {
  position: absolute;
  inset: 0;
  z-index: 1;
  pointer-events: none;
  display: flex;
  align-items: flex-start;
  justify-content: center;
  padding-top: clamp(0px, 1vh, 28px);
  overflow: hidden;
}

.illus-mega-scene {
  display: flex;
  flex-direction: row;
  align-items: flex-end;
  justify-content: center;
  width: min(215vw, 3000px);
  height: min(86vh, 1020px);
  flex-shrink: 0;
  opacity: 0.34;
  filter: drop-shadow(0 28px 56px rgba(0, 0, 0, 0.4));
  mask-image: radial-gradient(
    ellipse 70% 62% at 50% 48%,
    rgba(0, 0, 0, 0.94) 0%,
    rgba(0, 0, 0, 0.4) 48%,
    transparent 74%
  );
  -webkit-mask-image: radial-gradient(
    ellipse 70% 62% at 50% 48%,
    rgba(0, 0, 0, 0.94) 0%,
    rgba(0, 0, 0, 0.4) 48%,
    transparent 74%
  );
  animation: mega-scene-drift 28s ease-in-out infinite alternate;
}

@keyframes mega-scene-drift {
  from {
    transform: translateY(6px) scale(1);
  }
  to {
    transform: translateY(-18px) scale(1.04);
  }
}

.illus-books {
  position: relative;
  width: min(54vw, 560px);
  height: auto;
  flex: 0 0 auto;
  margin-right: -min(20vw, 240px);
  margin-bottom: -min(8vh, 72px);
}

.illus-agents {
  position: relative;
  width: min(128vw, 1480px);
  height: auto;
  flex: 0 0 auto;
  margin-left: -min(10vw, 120px);
}

.agent-link--dash,
.agent-link--dash2 {
  animation: agent-dash 4.8s linear infinite;
}

.agent-link--dash2 {
  animation-duration: 5.6s;
  animation-direction: reverse;
}

@keyframes agent-dash {
  to {
    stroke-dashoffset: -48;
  }
}

.bubble-a,
.bubble-b,
.bubble-c {
  animation: bubble-pulse 2.6s ease-in-out infinite;
}

.bubble-b {
  animation-delay: -0.9s;
}

.bubble-c {
  animation-delay: -1.6s;
}

@keyframes bubble-pulse {
  0%,
  100% {
    opacity: 0.72;
  }
  50% {
    opacity: 1;
  }
}

.illus-agents :deep(.robot .dot) {
  animation: typing-dot 1.2s ease-in-out infinite;
}

.illus-agents :deep(.robot .dot.d2) {
  animation-delay: 0.2s;
}

.illus-agents :deep(.robot .dot.d3) {
  animation-delay: 0.38s;
}

@keyframes typing-dot {
  0%,
  75%,
  100% {
    opacity: 0.25;
  }
  35% {
    opacity: 1;
  }
}

@media (max-width: 768px) {
  .illus-mega-scene {
    width: min(260vw, 3200px);
    height: min(64vh, 620px);
    opacity: 0.22;
  }

  .illus-books {
    width: min(78vw, 320px);
    margin-right: -min(36vw, 200px);
    margin-bottom: -min(4vh, 40px);
  }

  .illus-agents {
    width: min(165vw, 900px);
    margin-left: -min(48vw, 260px);
  }
}

.sky-glyphs {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: flex-start;
  justify-content: space-around;
  padding-top: clamp(48px, 12vh, 120px);
  font-family: var(--font-mono);
  font-size: clamp(56px, 14vw, 120px);
  font-weight: 600;
  letter-spacing: 0.04em;
  color: rgba(239, 231, 214, 0.04);
  user-select: none;

  span {
    animation: glyph-float 10s ease-in-out infinite;
  }
  span:nth-child(2) {
    animation-delay: -3s;
  }
  span:nth-child(3) {
    animation-delay: -6s;
  }
}

@keyframes glyph-float {
  0%,
  100% {
    transform: translateY(0);
    opacity: 0.35;
  }
  50% {
    transform: translateY(-12px);
    opacity: 0.55;
  }
}

.landing-hero {
  position: relative;
  z-index: 1;
  min-height: min(52vh, 560px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: clamp(40px, 8vh, 100px) clamp(22px, 5vw, 56px) clamp(32px, 5vh, 64px);
}

.hero-glow {
  position: absolute;
  left: 50%;
  top: 40%;
  width: min(90vw, 720px);
  height: min(50vw, 360px);
  transform: translate(-50%, -50%);
  background: radial-gradient(ellipse at center, rgba(25, 179, 165, 0.2), transparent 65%);
  filter: blur(40px);
  pointer-events: none;
}

.hero-inner {
  position: relative;
  z-index: 2;
  text-align: center;
  max-width: min(920px, 92vw);
}

.hero-eyebrow {
  margin: 0 0 clamp(16px, 2.5vh, 28px);
  font-family: var(--font-ui);
  font-size: clamp(13px, 1.4vw, 15px);
  letter-spacing: 0.35em;
  text-transform: uppercase;
  color: rgba(240, 75, 58, 0.9);
}

.hero-title {
  margin: 0 0 clamp(20px, 3vh, 36px);
  padding: 0;
  line-height: 1.08;
}

.hero-title__main {
  display: inline-block;
  font-family: var(--font-title);
  font-weight: 400;
  font-size: clamp(2.25rem, 6.5vw, 4.25rem);
  letter-spacing: 0.06em;
  background: linear-gradient(120deg, rgba(252, 248, 238, 0.98) 0%, rgba(239, 231, 214, 0.82) 40%, rgba(25, 179, 165, 0.95) 55%, rgba(252, 248, 238, 0.95) 100%);
  background-size: 200% auto;
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
  animation: title-shimmer 8s ease-in-out infinite;
  text-shadow: 0 0 40px rgba(0, 0, 0, 0.15);
}

@keyframes title-shimmer {
  0%,
  100% {
    background-position: 0% center;
  }
  50% {
    background-position: 100% center;
  }
}

.hero-lead {
  margin: 0 auto;
  max-width: 52rem;
  font-size: clamp(15px, 1.55vw, 18px);
  line-height: 1.85;
  color: rgba(239, 231, 214, 0.72);
}

.landing-showcase {
  position: relative;
  z-index: 1;
  padding: clamp(48px, 9vh, 120px) clamp(20px, 5vw, 56px) clamp(56px, 8vh, 100px);
}

.showcase-intro {
  max-width: min(1100px, 94vw);
  margin: 0 auto clamp(36px, 5vh, 56px);
  text-align: center;
}

.showcase-h2 {
  margin: 0 0 12px;
  font-family: var(--font-title);
  font-weight: 400;
  font-size: clamp(1.75rem, 3.5vw, 2.5rem);
  letter-spacing: 0.12em;
  color: rgba(252, 248, 238, 0.94);
}

.showcase-dek {
  margin: 0;
  font-size: clamp(14px, 1.35vw, 16px);
  line-height: 1.7;
  color: var(--text-dim);

  strong {
    color: rgba(242, 196, 109, 0.92);
    font-weight: 600;
  }
}

.showcase-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: clamp(22px, 3vw, 40px);
  max-width: min(1320px, 96vw);
  margin: 0 auto;
}

@media (max-width: 1024px) {
  .showcase-grid {
    grid-template-columns: 1fr;
    max-width: min(640px, 96vw);
  }
}

.showcase-card {
  border-radius: var(--radius-xl);
  border: 1px solid rgba(239, 231, 214, 0.14);
  background: linear-gradient(165deg, rgba(16, 18, 25, 0.88) 0%, rgba(10, 11, 15, 0.75) 100%);
  box-shadow: 0 24px 60px rgba(0, 0, 0, 0.45);
  padding: clamp(22px, 2.8vw, 32px) clamp(20px, 2.5vw, 28px) clamp(26px, 3.2vw, 36px);
  display: flex;
  flex-direction: column;
}

@media (min-width: 1025px) {
  .showcase-card {
    min-height: min(48vh, 440px);
  }
}

.card--read {
  border-top: 3px solid rgba(240, 75, 58, 0.55);
}

.card--social {
  border-top: 3px solid rgba(25, 179, 165, 0.55);
}

.card--lab {
  border-top: 3px solid rgba(242, 196, 109, 0.5);
}

.card-h {
  margin: 0 0 clamp(16px, 2vh, 22px);
  font-family: var(--font-title);
  font-weight: 400;
  font-size: clamp(1.25rem, 2.2vw, 1.65rem);
  letter-spacing: 0.08em;
  color: rgba(252, 248, 238, 0.96);
}

.card-body {
  flex: 1;
  font-family: var(--font-body);
  font-size: clamp(14px, 1.25vw, 15px);
  line-height: 1.85;
  color: rgba(239, 231, 214, 0.78);

  p {
    margin: 0 0 1.1em;
  }

  p:last-child {
    margin-bottom: 0;
  }

  strong {
    color: rgba(252, 248, 238, 0.92);
    font-weight: 600;
  }
}

.card-lab-cta {
  margin-top: clamp(18px, 2.5vh, 24px);
  padding-top: clamp(16px, 2vh, 20px);
  border-top: 1px solid rgba(239, 231, 214, 0.12);
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px 16px;
}

.card-lab-cta__label {
  font-family: var(--font-ui);
  font-size: clamp(14px, 1.3vw, 16px);
  letter-spacing: 0.2em;
  color: rgba(242, 196, 109, 0.95);
}

.btn-lab-try {
  appearance: none;
  cursor: pointer;
  padding: 10px 22px;
  border-radius: var(--radius-pill);
  border: 1px solid rgba(25, 179, 165, 0.45);
  background: linear-gradient(165deg, rgba(25, 179, 165, 0.28), rgba(25, 179, 165, 0.1));
  color: rgba(252, 248, 238, 0.96);
  font-family: var(--font-ui);
  font-size: 15px;
  letter-spacing: 0.22em;
  text-indent: 0.22em;
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.35), 0 0 24px rgba(25, 179, 165, 0.12);
  transition: transform var(--motion-fast) var(--motion-ease), box-shadow var(--motion-fast) var(--motion-ease),
    border-color var(--motion-fast) var(--motion-ease);
}

.btn-lab-try:hover {
  transform: translateY(-2px);
  border-color: rgba(25, 179, 165, 0.62);
  box-shadow: 0 16px 40px rgba(0, 0, 0, 0.42), 0 0 32px rgba(25, 179, 165, 0.2);
}

.landing-cta {
  position: relative;
  z-index: 1;
  min-height: min(38vh, 440px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: clamp(40px, 8vh, 100px) clamp(20px, 4vw, 40px) clamp(64px, 14vh, 160px);
  text-align: center;
}

.cta-line {
  width: min(200px, 40vw);
  height: 1px;
  margin-bottom: clamp(20px, 3vh, 32px);
  background: linear-gradient(90deg, transparent, rgba(239, 231, 214, 0.35), transparent);
}

.cta-hint {
  margin: 0 0 clamp(28px, 4vh, 40px);
  max-width: 28rem;
  font-family: var(--font-ui);
  font-size: clamp(13px, 1.2vw, 15px);
  letter-spacing: 0.12em;
  color: rgba(239, 231, 214, 0.52);
  line-height: 1.6;
}

.cta-buttons {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: clamp(16px, 2.5vw, 28px);
}

.btn-primary {
  position: relative;
  appearance: none;
  border: none;
  cursor: pointer;
  padding: clamp(18px, 2.2vh, 22px) clamp(36px, 5vw, 52px);
  border-radius: var(--radius-pill);
  font-family: var(--font-title);
  font-size: clamp(17px, 1.8vw, 20px);
  letter-spacing: 0.35em;
  text-indent: 0.35em;
  color: rgba(12, 14, 18, 0.92);
  background: linear-gradient(165deg, rgba(25, 179, 165, 0.95), rgba(18, 120, 112, 0.98));
  box-shadow:
    0 0 0 1px rgba(25, 179, 165, 0.5),
    0 20px 50px rgba(0, 0, 0, 0.5),
    0 0 48px rgba(25, 179, 165, 0.25);
  transition: transform var(--motion-fast) var(--motion-ease), box-shadow var(--motion-fast) var(--motion-ease);
}

.btn-primary:hover {
  transform: translateY(-3px) scale(1.02);
  box-shadow:
    0 0 0 1px rgba(25, 179, 165, 0.65),
    0 28px 64px rgba(0, 0, 0, 0.55),
    0 0 64px rgba(25, 179, 165, 0.35);
}

.btn-primary:active {
  transform: translateY(-1px) scale(1.01);
}

.btn-primary__glow {
  position: absolute;
  inset: -2px;
  border-radius: inherit;
  background: linear-gradient(120deg, transparent 30%, rgba(255, 255, 255, 0.35) 50%, transparent 70%);
  opacity: 0.5;
  animation: btn-glow 3s ease-in-out infinite;
  pointer-events: none;
  mix-blend-mode: overlay;
}

@keyframes btn-glow {
  0%,
  100% {
    transform: translateX(-40%) rotate(0deg);
  }
  50% {
    transform: translateX(40%) rotate(0deg);
  }
}

.btn-primary__text {
  position: relative;
  z-index: 1;
}

.btn-secondary {
  appearance: none;
  cursor: pointer;
  padding: clamp(16px, 2vh, 20px) clamp(32px, 4.5vw, 48px);
  border-radius: var(--radius-pill);
  border: 1px dashed rgba(242, 196, 109, 0.55);
  background: rgba(242, 196, 109, 0.08);
  color: rgba(242, 196, 109, 0.96);
  font-family: var(--font-ui);
  font-size: clamp(15px, 1.5vw, 17px);
  letter-spacing: 0.28em;
  text-indent: 0.28em;
  transition: background var(--motion-fast) var(--motion-ease), transform var(--motion-fast) var(--motion-ease);
}

.btn-secondary:hover {
  background: rgba(242, 196, 109, 0.16);
  transform: translateY(-2px);
}
</style>
