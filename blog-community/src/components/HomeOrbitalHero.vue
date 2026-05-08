<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

import heroImg from '@/assets/hero.png'

const props = defineProps({
  categories: { type: Array, default: () => [] },
  activeCategoryId: { type: [Number, String], default: 0 },
  featuredArticles: { type: Array, default: () => [] },
  hotAuthors: { type: Array, default: () => [] },
  seckills: { type: Array, default: () => [] },
})

const emit = defineEmits(['selectCategory', 'scrollToFeed'])

const router = useRouter()
const rootRef = ref(null)
const rx = ref(0)
const ry = ref(0)
const isNarrow = ref(false)
const reducedMotion = ref(false)

let mmNarrow = null
let mmReduced = null

function onMove(e) {
  if (reducedMotion.value) return
  // Only do parallax for mouse; avoid interfering with touch scroll.
  if (e?.pointerType && e.pointerType !== 'mouse') return
  const el = rootRef.value
  if (!el) return
  const r = el.getBoundingClientRect()
  const px = (e.clientX - r.left) / Math.max(1, r.width)
  const py = (e.clientY - r.top) / Math.max(1, r.height)
  // keep subtle
  rx.value = (py - 0.5) * -7
  ry.value = (px - 0.5) * 10
}

function onLeave() {
  rx.value = 0
  ry.value = 0
}

function updateMedia() {
  isNarrow.value = !!mmNarrow?.matches
  reducedMotion.value = !!mmReduced?.matches
}

onMounted(() => {
  mmNarrow = window.matchMedia?.('(max-width: 520px)') || null
  mmReduced = window.matchMedia?.('(prefers-reduced-motion: reduce)') || null
  updateMedia()
  mmNarrow?.addEventListener?.('change', updateMedia)
  mmReduced?.addEventListener?.('change', updateMedia)
})

onBeforeUnmount(() => {
  mmNarrow?.removeEventListener?.('change', updateMedia)
  mmReduced?.removeEventListener?.('change', updateMedia)
  mmNarrow = null
  mmReduced = null
})

const stageStyle = computed(() => ({
  '--rx': `${rx.value}deg`,
  '--ry': `${ry.value}deg`,
  '--hero': `url(${heroImg})`,
}))

function emitSelectCategory(id) {
  emit('selectCategory', id)
}

function goHotSeckill() {
  router.push({ path: '/hot', query: { section: 'seckill' } })
}

function openArticle(id) {
  if (!id) return
  router.push(`/article/${id}`)
}

function openAuthor(uid) {
  if (!uid) return
  router.push(`/user/${uid}`)
}

function scrollToFeed() {
  emit('scrollToFeed')
}

function safeText(s, max = 10) {
  const t = String(s || '').trim()
  if (t.length <= max) return t
  return `${t.slice(0, max)}…`
}

const catNodes = computed(() => {
  const list = Array.isArray(props.categories) ? props.categories : []
  if (!list.length) return []

  const active = list.find((c) => String(c?.id) === String(props.activeCategoryId))
  const rest = list.filter((c) => String(c?.id) !== String(props.activeCategoryId))
  const ordered = active ? [active, ...rest] : list
  const max = isNarrow.value ? 6 : 10
  return ordered.slice(0, max)
})

const featuredNodes = computed(() => {
  const list = Array.isArray(props.featuredArticles) ? props.featuredArticles : []
  const max = isNarrow.value ? 2 : 4
  return list.slice(0, max)
})

const authorNodes = computed(() => {
  const list = Array.isArray(props.hotAuthors) ? props.hotAuthors : []
  const max = isNarrow.value ? 2 : 4
  return list.slice(0, max)
})

const seckillNodes = computed(() => {
  const list = Array.isArray(props.seckills) ? props.seckills : []
  const max = isNarrow.value ? 1 : 2
  return list.slice(0, max)
})

const metaText = computed(() => {
  const c = catNodes.value.length
  const a = authorNodes.value.length
  const f = featuredNodes.value.length
  const s = seckillNodes.value.length
  return `分类 ${c} · 精选 ${f} · 作者 ${a} · 秒杀 ${s}`
})

function degAt(i, total, offsetDeg = 0) {
  if (!total) return `${offsetDeg}deg`
  return `${offsetDeg + (360 / total) * i}deg`
}

function catStyle(idx, total) {
  return {
    '--a': degAt(idx, total, -90),
    '--r': isNarrow.value ? '158px' : '230px',
    '--z': idx % 2 ? '14px' : '26px',
    '--d': `${idx * 60}ms`,
    '--b': `${-0.35 * idx}s`,
    '--bd': `${6 + (idx % 4)}s`,
    '--ba': isNarrow.value ? '5px' : '8px',
  }
}

function featuredStyle(idx, total) {
  return {
    '--a': degAt(idx, total, -20),
    '--r': isNarrow.value ? '118px' : '176px',
    '--z': '34px',
    '--d': `${120 + idx * 80}ms`,
    '--b': `${-0.42 * idx - 0.2}s`,
    '--bd': `${5.5 + (idx % 3)}s`,
    '--ba': isNarrow.value ? '6px' : '10px',
  }
}

function authorStyle(idx, total) {
  return {
    '--a': degAt(idx, total, 40),
    '--r': isNarrow.value ? '96px' : '142px',
    '--z': idx % 2 ? '22px' : '30px',
    '--d': `${200 + idx * 70}ms`,
    '--b': `${-0.5 * idx - 0.1}s`,
    '--bd': `${6.2 + (idx % 4) * 0.6}s`,
    '--ba': isNarrow.value ? '5px' : '9px',
  }
}

function seckillStyle(idx, total) {
  return {
    '--a': degAt(idx, total, 120),
    '--r': isNarrow.value ? '132px' : '196px',
    '--z': '18px',
    '--d': `${280 + idx * 90}ms`,
    '--b': `${-0.6 * idx - 0.35}s`,
    '--bd': `${5.2 + idx * 0.8}s`,
    '--ba': isNarrow.value ? '6px' : '10px',
  }
}
</script>

<template>
  <section
    ref="rootRef"
    class="orbital"
    :class="{ narrow: isNarrow, reduced: reducedMotion }"
    :style="stageStyle"
    @pointermove="onMove"
    @pointerleave="onLeave"
    aria-label="Home orbital hero"
  >
    <div class="stage">
      <div class="center" role="group" aria-label="Center theme">
        <div class="kicker">EDITORIAL</div>
        <h1 class="title">今日上版</h1>
        <p class="sub">围绕中心主题漂浮的入口，点击即可直达文章、作者、分类与秒杀。</p>
        <div class="meta">{{ metaText }}</div>
        <div class="actions">
          <button type="button" class="cta" @click="scrollToFeed">开始浏览</button>
          <button type="button" class="ghost" @click="goHotSeckill">去秒杀</button>
        </div>
      </div>

      <div class="orbit" aria-hidden="true">
        <div class="ring ring-cats">
          <button
            v-for="(c, idx) in catNodes"
            :key="`cat-${c.id}`"
            type="button"
            class="node node-cat"
            :class="{ on: String(c.id) === String(activeCategoryId) }"
            :style="catStyle(idx, catNodes.length)"
            @click="emitSelectCategory(c.id)"
           >
            <span class="inner">
              <span class="counter">
                <span class="label">{{ safeText(c.name, isNarrow ? 6 : 8) }}</span>
              </span>
            </span>
          </button>
        </div>

        <div class="ring ring-featured">
          <button
            v-for="(a, idx) in featuredNodes"
            :key="`feat-${a.id}`"
            type="button"
            class="node node-article"
            :style="featuredStyle(idx, featuredNodes.length)"
            @click="openArticle(a.id)"
          >
            <span class="inner">
              <span class="counter">
                <span class="cap">精选</span>
                <span class="label">{{ safeText(a.title, isNarrow ? 8 : 12) }}</span>
                <span class="num">❤ {{ a.likeCount ?? 0 }}</span>
              </span>
            </span>
          </button>
        </div>

        <div class="ring ring-authors">
          <button
            v-for="(u, idx) in authorNodes"
            :key="`au-${u.userId}`"
            type="button"
            class="node node-author"
            :style="authorStyle(idx, authorNodes.length)"
            @click="openAuthor(u.userId)"
          >
            <span class="inner">
              <span class="counter">
                <span class="avatar">
                  <img v-if="u.avatar" :src="u.avatar" alt="" />
                  <span v-else class="av-fallback" aria-hidden="true">A</span>
                </span>
                <span class="label">{{ safeText(u.nickname, isNarrow ? 6 : 8) }}</span>
              </span>
            </span>
          </button>
        </div>

        <div class="ring ring-seckill">
          <button
            v-for="(s, idx) in seckillNodes"
            :key="`sk-${s.voucherId}`"
            type="button"
            class="node node-seckill"
            :style="seckillStyle(idx, seckillNodes.length)"
            @click="goHotSeckill"
          >
            <span class="inner">
              <span class="counter">
                <span class="cap">秒杀</span>
                <span class="label">{{ safeText(s.title, isNarrow ? 8 : 10) }}</span>
                <span class="num">¥{{ s.price }}</span>
              </span>
            </span>
          </button>
        </div>
      </div>

      <div class="backplate" aria-hidden="true" />
    </div>
  </section>
</template>

<style scoped lang="scss">
.orbital {
  margin: 6px 0 14px;
  border: 1px solid var(--line);
  border-radius: var(--radius-xl);
  overflow: hidden;
  background: linear-gradient(180deg, rgba(16, 18, 25, 0.86), rgba(16, 18, 25, 0.62));
  box-shadow: var(--shadow-elevated);
}

.stage {
  position: relative;
  min-height: min(520px, 66vh);
  padding: 18px;
  perspective: 900px;
  transform-style: preserve-3d;
}

.backplate {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background-image: radial-gradient(700px 420px at 50% 42%, rgba(25, 179, 165, 0.14), transparent 60%),
    radial-gradient(640px 420px at 55% 56%, rgba(240, 75, 58, 0.12), transparent 62%),
    var(--hero);
  background-size: cover;
  background-position: center;
  opacity: 0.16;
  filter: saturate(0.92) contrast(1.02) blur(0.2px);
}

.center {
  position: relative;
  z-index: 2;
  width: min(520px, 100%);
  margin: 22px auto 0;
  padding: 18px 16px;
  border-radius: 22px;
  border: 1px solid rgba(239, 231, 214, 0.16);
  background: linear-gradient(180deg, rgba(12, 13, 16, 0.62), rgba(12, 13, 16, 0.36));
  backdrop-filter: blur(10px);
  box-shadow: 0 22px 60px rgba(0, 0, 0, 0.62);
  transform: translateZ(46px) rotateX(var(--rx)) rotateY(var(--ry));
  transition: transform 220ms var(--motion-ease);
}

.kicker {
  font-family: var(--font-ui);
  letter-spacing: 2.2px;
  font-size: 12px;
  color: rgba(242, 196, 109, 0.92);
  display: inline-flex;
  padding: 6px 10px;
  border-radius: 999px;
  background: rgba(242, 196, 109, 0.08);
  border: 1px solid rgba(242, 196, 109, 0.28);
}

.title {
  margin: 10px 0 8px;
  font-family: var(--font-title);
  font-weight: 400;
  letter-spacing: 0.9px;
  font-size: clamp(30px, 4vw, 40px);
  line-height: 1.12;
}

.sub {
  margin: 0;
  color: rgba(239, 231, 214, 0.7);
  font-size: 14px;
  line-height: 1.55;
}

.meta {
  margin-top: 10px;
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  font-size: 12px;
  color: rgba(239, 231, 214, 0.66);
}

.actions {
  margin-top: 14px;
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.cta,
.ghost {
  appearance: none;
  border: 1px solid var(--line);
  background: rgba(239, 231, 214, 0.06);
  color: rgba(239, 231, 214, 0.86);
  border-radius: var(--radius-pill);
  padding: 10px 14px;
  cursor: pointer;
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  transition: transform var(--motion-fast) var(--motion-ease), background var(--motion-fast) var(--motion-ease),
    border-color var(--motion-fast) var(--motion-ease);
}

.cta {
  border-color: rgba(25, 179, 165, 0.42);
  background: rgba(25, 179, 165, 0.12);
}

.cta:hover,
.ghost:hover {
  transform: translateY(-1px);
  background: rgba(239, 231, 214, 0.1);
}

.orbit {
  position: absolute;
  inset: 0;
  z-index: 3;
  pointer-events: none;
  transform: rotateX(var(--rx)) rotateY(var(--ry));
  transform-style: preserve-3d;
}

.ring {
  position: absolute;
  inset: 0;
  transform-style: preserve-3d;
}

.ring-cats {
  --spinDur: 30s;
  animation: ringSpin var(--spinDur) linear infinite;
}

.ring-cats .counter {
  animation: counterSpin var(--spinDur) linear infinite reverse;
}

.ring-featured {
  --spinDur: 44s;
  animation: ringSpin var(--spinDur) linear infinite reverse;
}

.ring-featured .counter {
  animation: counterSpin var(--spinDur) linear infinite;
}

.ring-authors {
  --spinDur: 36s;
  animation: ringSpin var(--spinDur) linear infinite;
}

.ring-authors .counter {
  animation: counterSpin var(--spinDur) linear infinite reverse;
}

.ring-seckill {
  --spinDur: 52s;
  animation: ringSpin var(--spinDur) linear infinite reverse;
}

.ring-seckill .counter {
  animation: counterSpin var(--spinDur) linear infinite;
}

.node {
  position: absolute;
  left: 50%;
  top: 50%;
  pointer-events: auto;
  transform-style: preserve-3d;
  transform:
    translate(-50%, -50%)
    rotate(var(--a))
    translateX(var(--r))
    translateZ(var(--z))
    rotate(calc(-1 * var(--a)));

  border: 1px solid rgba(239, 231, 214, 0.16);
  border-radius: 18px;
  padding: 10px 12px;
  background: rgba(12, 13, 16, 0.58);
  backdrop-filter: blur(10px);
  box-shadow: 0 20px 52px rgba(0, 0, 0, 0.58);
  color: rgba(239, 231, 214, 0.88);
  cursor: pointer;
  min-width: 86px;
  max-width: 190px;
  text-align: left;
  opacity: 0;
  animation: nodeIn 520ms var(--motion-ease) var(--d) both;
}

.inner {
  position: relative;
  z-index: 1;
  display: block;
  will-change: transform;
  animation: bob var(--bd, 6.5s) ease-in-out infinite;
  animation-delay: var(--b, 0s);
}

.counter {
  display: block;
  will-change: transform;
}

.node::after {
  content: '';
  position: absolute;
  inset: 0;
  border-radius: inherit;
  pointer-events: none;
  background: linear-gradient(180deg, rgba(239, 231, 214, 0.08), transparent 50%, rgba(239, 231, 214, 0.06));
  opacity: 0.6;
}

.node:hover {
  border-color: rgba(25, 179, 165, 0.36);
  transform:
    translate(-50%, -50%)
    rotate(var(--a))
    translateX(var(--r))
    translateZ(calc(var(--z) + 10px))
    rotate(calc(-1 * var(--a)));
}

.node-cat {
  border-radius: 999px;
  padding: 10px 14px;
  min-width: unset;
}

.node-cat.on {
  border-color: rgba(25, 179, 165, 0.5);
  background: rgba(25, 179, 165, 0.12);
}

.node-article {
  border-radius: 20px;
  border-color: rgba(242, 196, 109, 0.24);
}

.node-author {
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
}

.node-seckill {
  border-radius: 18px;
  border-color: rgba(240, 75, 58, 0.22);
}

.cap {
  display: inline-flex;
  font-family: var(--font-ui);
  letter-spacing: 1.2px;
  font-size: 11px;
  color: rgba(239, 231, 214, 0.6);
  margin-bottom: 4px;
}

.label {
  display: block;
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  font-size: 14px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.num {
  display: block;
  margin-top: 6px;
  font-family: var(--font-ui);
  letter-spacing: 0.6px;
  font-size: 12px;
  color: rgba(242, 196, 109, 0.92);
}

.avatar {
  width: 30px;
  height: 30px;
  border-radius: 999px;
  overflow: hidden;
  border: 1px solid rgba(239, 231, 214, 0.14);
  background: rgba(0, 0, 0, 0.2);
  flex: none;
  display: grid;
  place-items: center;
}

.avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.av-fallback {
  font-family: var(--font-ui);
  letter-spacing: 1px;
  color: rgba(239, 231, 214, 0.6);
}

@keyframes nodeIn {
  from {
    opacity: 0;
    transform:
      translate(-50%, -50%)
      rotate(var(--a))
      translateX(calc(var(--r) - 10px))
      translateZ(calc(var(--z) - 8px))
      rotate(calc(-1 * var(--a)));
  }
  to {
    opacity: 1;
    transform:
      translate(-50%, -50%)
      rotate(var(--a))
      translateX(var(--r))
      translateZ(var(--z))
      rotate(calc(-1 * var(--a)));
  }
}

@keyframes ringSpin {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}

@keyframes counterSpin {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}

@keyframes bob {
  0%,
  100% {
    transform: translateY(calc(-1 * var(--ba, 8px)));
  }
  50% {
    transform: translateY(var(--ba, 8px));
  }
}

@media (max-width: 520px) {
  .stage {
    min-height: min(480px, 64vh);
    padding: 14px;
  }
  .center {
    margin-top: 18px;
    padding: 16px 14px;
  }
  .node {
    max-width: 160px;
    padding: 9px 10px;
  }
}

.orbital.narrow {
  .ring-cats {
    --spinDur: 40s;
  }
  .ring-featured {
    --spinDur: 56s;
  }
  .ring-authors {
    --spinDur: 46s;
  }
  .ring-seckill {
    --spinDur: 64s;
  }
}

.orbital.reduced {
  .ring,
  .inner,
  .counter {
    animation: none !important;
  }
}

@media (prefers-reduced-motion: reduce) {
  .center,
  .orbit {
    transform: none !important;
  }
  .node {
    animation: none;
    opacity: 1;
  }

  .ring,
  .inner,
  .counter {
    animation: none !important;
  }
}
</style>
