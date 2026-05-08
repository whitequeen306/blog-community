<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'

const props = defineProps({
  title: { type: String, required: true },
  kicker: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  items: { type: Array, default: () => [] },
  getKey: { type: Function, required: true },
  getMetric: { type: Function, required: true },
  minSize: { type: Number, default: 86 },
  maxSize: { type: Number, default: 190 },
  maxItems: { type: Number, default: 60 },
})

const emit = defineEmits(['select', 'centerClick'])

const rootRef = ref(null)
const reducedMotion = ref(false)
const isNarrow = ref(false)
const introId = ref(0)
const tetherId = ref(
  (globalThis.crypto?.randomUUID?.() || `t${Math.random().toString(16).slice(2)}${Date.now().toString(16)}`).replace(/[^a-zA-Z0-9_-]/g, '')
)
let mmReduced = null
let mmNarrow = null

const bounds = reactive({ w: 0, h: 0 })
let ro = null

function updateMedia() {
  reducedMotion.value = !!mmReduced?.matches
  isNarrow.value = !!mmNarrow?.matches
}

onMounted(() => {
  mmReduced = window.matchMedia?.('(prefers-reduced-motion: reduce)') || null
  mmNarrow = window.matchMedia?.('(max-width: 520px)') || null
  updateMedia()
  mmReduced?.addEventListener?.('change', updateMedia)
  mmNarrow?.addEventListener?.('change', updateMedia)

  const el = rootRef.value
  if (el) {
    const r = el.getBoundingClientRect?.()
    if (r) {
      bounds.w = r.width
      bounds.h = r.height
    }
  }
  if (el && 'ResizeObserver' in window) {
    ro = new ResizeObserver((entries) => {
      const r = entries?.[0]?.contentRect
      if (!r) return
      bounds.w = r.width
      bounds.h = r.height
    })
    ro.observe(el)
  }
})

onBeforeUnmount(() => {
  mmReduced?.removeEventListener?.('change', updateMedia)
  mmNarrow?.removeEventListener?.('change', updateMedia)
  mmReduced = null
  mmNarrow = null
  ro?.disconnect?.()
  ro = null
})

function hash01(input) {
  const s = String(input ?? '')
  let h = 2166136261
  for (let i = 0; i < s.length; i++) {
    h ^= s.charCodeAt(i)
    h = Math.imul(h, 16777619)
  }
  // 0..1
  return ((h >>> 0) % 100000) / 100000
}

function clamp(n, a, b) {
  return Math.min(b, Math.max(a, n))
}

function clampEllipse(x, y, rx, ry) {
  const nx = x / Math.max(1e-6, rx)
  const ny = y / Math.max(1e-6, ry)
  const d = Math.sqrt(nx * nx + ny * ny)
  if (d <= 1) return { x, y }
  const s = 1 / d
  return { x: x * s, y: y * s }
}

const rawNodes = computed(() => {
  const list = Array.isArray(props.items) ? props.items : []
  return list.slice(0, Math.max(0, props.maxItems)).map((item, idx) => {
    const key = props.getKey(item)
    const metric = Number(props.getMetric(item) || 0)
    return { item, idx, key, metric }
  })
})

const metricRange = computed(() => {
  const arr = rawNodes.value
  if (!arr.length) return { min: 0, max: 0 }
  let min = Infinity
  let max = -Infinity
  for (const n of arr) {
    const v = Number(n.metric || 0)
    if (v < min) min = v
    if (v > max) max = v
  }
  if (!Number.isFinite(min)) min = 0
  if (!Number.isFinite(max)) max = 0
  return { min, max }
})

function normMetric(v) {
  const { min, max } = metricRange.value
  if (max <= min) return 0.55
  return clamp((Number(v || 0) - min) / (max - min), 0, 1)
}

function stageHeightPx(n) {
  // More items -> larger stage to reduce crowding.
  const base = isNarrow.value ? 560 : 620
  const extra = Math.max(0, n - (isNarrow.value ? 16 : 20))
  return clamp(base + extra * 16, base, isNarrow.value ? 980 : 1120)
}

const stageStyle = computed(() => {
  const n = rawNodes.value.length
  return {
    '--stageH': `${stageHeightPx(n)}px`,
  }
})

function computePos(idx, total, key, t) {
  const w = Number(bounds.w || 0)
  const h = Number(bounds.h || 0)
  const minSide = Math.max(1, Math.min(w, h))
  const maxR = minSide * (isNarrow.value ? 0.46 : 0.42)

  // Phyllotaxis spiral for even-ish distribution.
  const golden = 2.399963229728653 // radians
  const i = idx + 0.5
  const n = Math.max(1, total)
  const r = Math.sqrt(i / n) * maxR
  const a = i * golden
  const sx = Math.cos(a)
  const sy = Math.sin(a)

  const j1 = hash01(`${key}:j1`) - 0.5
  const j2 = hash01(`${key}:j2`) - 0.5
  const jitter = isNarrow.value ? 10 : 16

  const x = r * sx + j1 * jitter
  const y = r * sy * 0.76 + j2 * jitter

  const zBase = (hash01(`${key}:z`) - 0.5) * (isNarrow.value ? 34 : 46)
  const z = zBase + (t - 0.5) * (isNarrow.value ? 54 : 74)

  return { x, y, z }
}

function relaxLayout(list, { maxR, yScale, centerR }) {
  // Simple deterministic 2D collision-avoidance for clickability.
  const pad = isNarrow.value ? 10 : 12
  const iters = isNarrow.value ? 22 : 28
  const spring = 0.08

  const pts = list.map((n) => ({
    key: n.key,
    x: n.pos.x,
    y: n.pos.y,
    z: n.pos.z,
    tx: n.pos.x,
    ty: n.pos.y,
    r: Math.max(14, n.size / 2 + pad),
    // Larger nodes move a bit less.
    w: 1 / Math.max(1, n.size * n.size),
  }))

  const rx = maxR
  const ry = maxR * yScale

  for (let k = 0; k < iters; k++) {
    // Pairwise separation.
    for (let i = 0; i < pts.length; i++) {
      for (let j = i + 1; j < pts.length; j++) {
        const a = pts[i]
        const b = pts[j]
        let dx = b.x - a.x
        let dy = b.y - a.y
        let d2 = dx * dx + dy * dy
        const minD = a.r + b.r
        if (d2 >= minD * minD) continue
        if (d2 < 1e-6) {
          // Stable pseudo-random nudge.
          const ang = hash01(`${a.key}:${b.key}:n`) * Math.PI * 2
          dx = Math.cos(ang)
          dy = Math.sin(ang)
          d2 = dx * dx + dy * dy
        }
        const d = Math.sqrt(d2)
        const overlap = minD - d
        const nx = dx / d
        const ny = dy / d
        const wa = a.w
        const wb = b.w
        const sum = wa + wb
        const sa = sum ? (wa / sum) : 0.5
        const sb = sum ? (wb / sum) : 0.5
        a.x -= nx * overlap * sa
        a.y -= ny * overlap * sa
        b.x += nx * overlap * sb
        b.y += ny * overlap * sb
      }
    }

    // Keep nodes outside the center sphere hit area.
    for (const p of pts) {
      const d2 = p.x * p.x + p.y * p.y
      const minD = centerR + p.r
      if (d2 >= minD * minD) continue
      const d = Math.sqrt(Math.max(1e-6, d2))
      const nx = p.x / d
      const ny = p.y / d
      const push = (minD - d)
      p.x += nx * push
      p.y += ny * push
    }

    // Spring back toward target and stay within bounds.
    for (const p of pts) {
      p.x += (p.tx - p.x) * spring
      p.y += (p.ty - p.y) * spring
      const clamped = clampEllipse(p.x, p.y, rx, ry)
      p.x = clamped.x
      p.y = clamped.y
    }
  }

  const out = new Map()
  for (const p of pts) out.set(String(p.key), { x: p.x, y: p.y, z: p.z })
  return out
}

const nodes = computed(() => {
  const arr = rawNodes.value
  const total = arr.length

  const w = Number(bounds.w || 0)
  const h = Number(bounds.h || 0)
  const minSide = Math.max(1, Math.min(w, h))
  const yScale = 0.76
  const maxR = minSide * (isNarrow.value ? 0.46 : 0.42)
  const centerDiam = Math.min(240, w * 0.46, h * 0.46)
  const centerR = Math.max(80, centerDiam / 2) + (isNarrow.value ? 18 : 24)

  const base = arr.map((n) => {
    const t = normMetric(n.metric)
    const size = Math.round(props.minSize + t * (props.maxSize - props.minSize))
    const key = n.key
    const pos = computePos(n.idx, total, key, t)

    const fd = 5.4 + hash01(`${key}:fd`) * 3.8
    const del = -hash01(`${key}:del`) * fd
    const tilt = (hash01(`${key}:tilt`) - 0.5) * 10

    return {
      ...n,
      t,
      size,
      pos,
      fd,
      del,
      tilt,
    }
  })

  const relaxed = relaxLayout(base, { maxR, yScale, centerR })
  return base.map((n) => {
    const rpos = relaxed.get(String(n.key))
    const pos = rpos ? { ...n.pos, x: rpos.x, y: rpos.y } : n.pos
    const zi = 1000 + Math.round(pos.z * 3)
    const idel = Math.round(hash01(`${n.key}:idel:${introId.value}`) * 420)

    // Intro starts further out and higher Z.
    const x0 = Math.round(pos.x * 1.9 + (hash01(`${n.key}:ix`) - 0.5) * (isNarrow.value ? 70 : 110))
    const y0 = Math.round(pos.y * 1.9 + (hash01(`${n.key}:iy`) - 0.5) * (isNarrow.value ? 60 : 90))
    const z0 = Math.round(pos.z + (isNarrow.value ? 220 : 280) + hash01(`${n.key}:iz`) * 140)

    return {
      ...n,
      pos,
      zi,
      idel,
      x0,
      y0,
      z0,
    }
  })
})

function nodeStyle(n) {
  return {
    '--x': `${Math.round(n.pos.x)}px`,
    '--y': `${Math.round(n.pos.y)}px`,
    '--z': `${Math.round(n.pos.z)}px`,
    '--x0': `${Math.round(n.x0)}px`,
    '--y0': `${Math.round(n.y0)}px`,
    '--z0': `${Math.round(n.z0)}px`,
    '--sz': `${Math.round(n.size)}px`,
    '--fd': `${n.fd.toFixed(2)}s`,
    '--fdel': `${n.del.toFixed(2)}s`,
    '--tilt': `${n.tilt.toFixed(2)}deg`,
    '--zi': `${Number.isFinite(n.zi) ? n.zi : 0}`,
    '--idel': `${Number.isFinite(n.idel) ? n.idel : 0}ms`,
  }
}

function select(item) {
  emit('select', item)
}

function onNodeKeydown(e, item) {
  const k = e?.key
  if (k === 'Enter' || k === ' ') {
    e.preventDefault()
    select(item)
  }
}

function onCenterClick() {
  emit('centerClick')
}

const viewBox = computed(() => {
  const w = Math.max(1, Number(bounds.w || 1))
  const h = Math.max(1, Number(bounds.h || 1))
  return `${-w / 2} ${-h / 2} ${w} ${h}`
})

const lines = computed(() => {
  return nodes.value.map((n) => {
    const op = clamp(0.22 + n.t * 0.55, 0.18, 0.82)
    const sw = 0.9 + n.t * 1.2
    return { key: n.key, x: n.pos.x, y: n.pos.y, op, sw }
  })
})

const tetherGradId = computed(() => `tetherGrad-${tetherId.value}`)
const tetherGradUrl = computed(() => `url(#${tetherGradId.value})`)

watch(
  () => rawNodes.value.map((n) => String(n.key)).join('|'),
  () => {
    if (!reducedMotion.value) introId.value++
  }
)

watch(
  () => `${Math.round(bounds.w)}x${Math.round(bounds.h)}:${isNarrow.value ? 1 : 0}`,
  () => {
    if (!reducedMotion.value) introId.value++
  }
)
</script>

<template>
  <section ref="rootRef" class="float-field" :class="{ reduced: reducedMotion, narrow: isNarrow }" :style="stageStyle">
    <div class="stage">
      <button type="button" class="center" @click="onCenterClick" aria-label="Center sphere">
        <div class="sphere" aria-hidden="true" />
        <div class="center-text">
          <div v-if="kicker" class="kicker">{{ kicker }}</div>
          <div class="title">{{ title }}</div>
          <div v-if="subtitle" class="sub">{{ subtitle }}</div>
        </div>
      </button>

      <svg v-if="!reducedMotion" class="tethers" :viewBox="viewBox" aria-hidden="true">
        <defs>
          <linearGradient :id="tetherGradId" x1="0" y1="0" x2="1" y2="0">
            <stop offset="0" stop-color="#f2c46d" stop-opacity="0.72" />
            <stop offset="1" stop-color="#19b3a5" stop-opacity="0.66" />
          </linearGradient>
        </defs>
        <line
          v-for="l in lines"
          :key="String(l.key)"
          x1="0"
          y1="0"
          :x2="l.x"
          :y2="l.y"
          :stroke-width="l.sw"
          :stroke="tetherGradUrl"
          :opacity="l.op"
          vector-effect="non-scaling-stroke"
        />
      </svg>

      <div class="cloud" aria-label="Floating nodes">
        <div
          v-for="n in nodes"
          :key="`${String(n.key)}:${introId}`"
          class="node"
          :style="nodeStyle(n)"
          @click="select(n.item)"
          @keydown="(e) => onNodeKeydown(e, n.item)"
          role="button"
          tabindex="0"
        >
          <div class="bob">
            <div class="card">
              <slot name="node" :item="n.item" :metric="n.metric" :size="n.size" :t="n.t" :idx="n.idx" />
            </div>
          </div>
        </div>
      </div>

      <div class="backplate" aria-hidden="true" />
    </div>
  </section>
</template>

<style scoped lang="scss">
.float-field {
  border: 1px solid var(--line);
  border-radius: var(--radius-xl);
  overflow: hidden;
  background:
    radial-gradient(760px 520px at 50% 42%, rgba(25, 179, 165, 0.13), transparent 60%),
    radial-gradient(720px 520px at 55% 60%, rgba(240, 75, 58, 0.1), transparent 62%),
    linear-gradient(180deg, rgba(16, 18, 25, 0.88), rgba(16, 18, 25, 0.62));
  box-shadow: var(--shadow-elevated);
}

.stage {
  position: relative;
  height: var(--stageH, 620px);
  min-height: 520px;
  padding: 18px;
  /* 禁用 3D 透视：子元素 translateZ 会与中心球参与同一 3D 命中顺序，导致多数漂浮卡片点不中。 */
  transform-style: flat;
}

.backplate {
  position: absolute;
  inset: 0;
  z-index: 0;
  pointer-events: none;
  background:
    radial-gradient(500px 260px at 50% 46%, rgba(239, 231, 214, 0.06), transparent 70%),
    radial-gradient(420px 240px at 44% 56%, rgba(242, 196, 109, 0.06), transparent 72%);
  opacity: 0.9;
  filter: blur(0.2px);
}

.center {
  position: absolute;
  left: 50%;
  top: 50%;
  transform: translate(-50%, -50%);
  /* Below .tethers / .cloud so floating cards receive clicks (center was blocking most hits). */
  z-index: 1;
  border: 0;
  background: transparent;
  padding: 0;
  cursor: pointer;
  color: inherit;
  /* 球体区域穿透点击，避免挡在卡片后面；仅中间文案区接收「中心」点击。 */
  pointer-events: none;
}

.sphere {
  pointer-events: none;
  width: min(240px, 46vw);
  height: min(240px, 46vw);
  border-radius: 999px;
  border: 1px solid rgba(239, 231, 214, 0.18);
  background:
    radial-gradient(closest-side at 35% 30%, rgba(239, 231, 214, 0.14), transparent 56%),
    radial-gradient(closest-side at 60% 70%, rgba(25, 179, 165, 0.18), transparent 60%),
    radial-gradient(closest-side at 68% 28%, rgba(242, 196, 109, 0.18), transparent 62%),
    linear-gradient(180deg, rgba(12, 13, 16, 0.66), rgba(12, 13, 16, 0.4));
  box-shadow: 0 30px 90px rgba(0, 0, 0, 0.62);
}

.center-text {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  text-align: center;
  padding: 18px;
  pointer-events: auto;
  cursor: pointer;
}

.kicker {
  font-family: var(--font-ui);
  letter-spacing: 2.6px;
  font-size: 12px;
  color: rgba(242, 196, 109, 0.92);
  display: inline-flex;
  padding: 6px 10px;
  border-radius: 999px;
  background: rgba(242, 196, 109, 0.08);
  border: 1px solid rgba(242, 196, 109, 0.28);
  margin-bottom: 10px;
}

.title {
  font-family: var(--font-title);
  font-weight: 400;
  letter-spacing: 0.9px;
  font-size: clamp(22px, 3.2vw, 34px);
  line-height: 1.1;
}

.sub {
  margin-top: 10px;
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  font-size: 12px;
  color: rgba(239, 231, 214, 0.65);
}

.cloud {
  position: absolute;
  inset: 0;
  /* Above .center: nodes must be clickable over the center sphere/title. */
  z-index: 5;
  transform-style: flat;
}

.tethers {
  position: absolute;
  inset: 0;
  z-index: 2;
  pointer-events: none;
  filter: drop-shadow(0 0 6px rgba(25, 179, 165, 0.14));
  opacity: 0;
  animation: tethersIn 520ms var(--motion-ease) both;
  animation-delay: 640ms;
}


.node {
  position: absolute;
  left: 50%;
  top: 50%;
  transform:
    translate(-50%, -50%)
    translate(var(--x), var(--y))
    rotateZ(var(--tilt));
  width: var(--sz);
  height: var(--sz);
  cursor: pointer;
  transform-style: flat;
  color: inherit;
  user-select: none;
  z-index: var(--zi);
}

.node {
  animation: flyIn 760ms var(--motion-ease) both;
  animation-delay: var(--idel);
}

.node:focus-visible .card {
  border-color: rgba(242, 196, 109, 0.42);
  box-shadow: 0 0 0 3px rgba(242, 196, 109, 0.14), var(--shadow-elevated);
}

.bob {
  width: 100%;
  height: 100%;
  transform-style: flat;
  animation: bob var(--fd) ease-in-out infinite;
  animation-delay: var(--fdel);
}

.card {
  width: 100%;
  height: 100%;
  border-radius: 22px;
  border: 1px solid rgba(239, 231, 214, 0.16);
  background: rgba(12, 13, 16, 0.58);
  backdrop-filter: blur(10px);
  box-shadow: 0 22px 60px rgba(0, 0, 0, 0.58);
  transition: transform var(--motion-fast) var(--motion-ease), border-color var(--motion-fast) var(--motion-ease),
    box-shadow var(--motion-fast) var(--motion-ease), background var(--motion-fast) var(--motion-ease);
  transform: none;
  overflow: hidden;
}

.node:hover .card {
  transform: translateY(-3px);
  border-color: rgba(25, 179, 165, 0.34);
  box-shadow: var(--shadow-elevated);
  background: rgba(16, 18, 25, 0.74);
}

.float-field.reduced {
  .bob {
    animation: none !important;
  }

  .node {
    animation: none !important;
  }
}

@keyframes flyIn {
  from {
    opacity: 0;
    transform:
      translate(-50%, -50%)
      translate(var(--x0), var(--y0))
      rotateZ(var(--tilt))
      scale(0.82);
    filter: blur(0.4px);
  }
  to {
    opacity: 1;
    transform:
      translate(-50%, -50%)
      translate(var(--x), var(--y))
      rotateZ(var(--tilt))
      scale(1);
    filter: blur(0);
  }
}

@keyframes tethersIn {
  from {
    opacity: 0;
    transform: scale(0.98);
  }
  to {
    opacity: 1;
    transform: scale(1);
  }
}

@keyframes bob {
  0%,
  100% {
    transform: translateY(-10px) rotateZ(-0.2deg);
  }
  50% {
    transform: translateY(10px) rotateZ(0.25deg);
  }
}

@media (max-width: 520px) {
  .stage {
    padding: 14px;
    min-height: 540px;
  }
  .card {
    border-radius: 18px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .bob {
    animation: none !important;
  }
}
</style>
