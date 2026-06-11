<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRouter } from 'vue-router'

import api, { shouldSilenceError } from '@/api'
import FloatingSphereField from '@/components/FloatingSphereField.vue'

/**
 * 文章流首页（游客可访问）路由：/feed
 * - 顶部分类：/api/category/list（若无则前端写死）
 * - 文章瀑布流两列：/api/article/list
 * - 下拉加载更多
 */

const categories = ref([])
const activeCategoryId = ref(0)

const scrollRootRef = ref(null)
const feedAnchorRef = ref(null)

const router = useRouter()

const state = reactive({
  list: [],
  page: 1,
  size: 10,
  hasMore: true,
  loading: false,
  loadingCats: false,
  loaded: false,
  errorText: '',
})

const hasArticles = computed(() => state.list.length > 0)

/** 兼容缓存/序列化后的字段名，保证点赞数有数值 */
function readLikeCount(row) {
  if (!row || typeof row !== 'object') return 0
  const raw = row.likeCount ?? row.like_count ?? row.likes
  const n = Number(raw)
  return Number.isFinite(n) ? n : 0
}

function normalizeArticleRow(row) {
  if (!row || typeof row !== 'object') return row
  const { image, ...rest } = row
  return { ...rest, likeCount: readLikeCount(rest) }
}

/** 漂浮区：当前已加载文章中按点赞数取前 6（与瀑布流分页无关，仅作热点展示） */
const floatingArticles = computed(() => {
  const list = Array.isArray(state.list) ? [...state.list] : []
  list.sort((a, b) => readLikeCount(b) - readLikeCount(a))
  return list.slice(0, 6)
})

const hasFloating = computed(() => floatingArticles.value.length > 0)

const activeCategoryName = computed(() => {
  const list = Array.isArray(categories.value) ? categories.value : []
  const found = list.find((c) => String(c?.id) === String(activeCategoryId.value))
  return String(found?.name || '')
})

async function loadCategories() {
  state.loadingCats = true
  try {
    const { data } = await api.get('/category/list')
    if (data.code !== 0) throw new Error(data.message || '加载分类失败')
    const list = data.data?.list || []
    categories.value = list
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载分类失败')
    categories.value = []
  } finally {
    state.loadingCats = false
  }
}

async function fetchList({ reset = false } = {}) {
  if (state.loading) return
  if (!state.hasMore && !reset) return
  state.loading = true
  state.errorText = ''
  try {
    const page = reset ? 1 : state.page
    const { data } = await api.get('/article/list', {
      params: {
        categoryId: activeCategoryId.value,
        page,
        size: state.size,
      },
    })
    if (data.code !== 0) throw new Error(data.message || '加载文章失败')
    const res = data.data
    const next = res.list || []
    const mapped = next.map(normalizeArticleRow)
    state.list = reset ? mapped : [...state.list, ...mapped]
    state.page = (res.page || page) + 1
    state.hasMore = !!res.hasMore
  } catch (e) {
    if (shouldSilenceError(e)) return
    state.errorText = e?.message || '加载文章失败'
    ElMessage.error(state.errorText)
    if (reset) state.hasMore = false
  } finally {
    state.loaded = true
    state.loading = false
  }
}

function scrollToFeed() {
  const root = scrollRootRef.value
  const anchor = feedAnchorRef.value
  if (!root || !anchor) return
  const rootRect = root.getBoundingClientRect()
  const anchorRect = anchor.getBoundingClientRect()
  const top = anchorRect.top - rootRect.top + root.scrollTop - 10
  root.scrollTo?.({ top: Math.max(0, top), behavior: 'smooth' })
}

async function changeCategory(id) {
  if (activeCategoryId.value === id) return
  activeCategoryId.value = id
  state.page = 1
  state.hasMore = true
  await fetchList({ reset: true })
}

function onScroll(e) {
  const el = e.target
  if (!el) return
  const nearBottom = el.scrollTop + el.clientHeight >= el.scrollHeight - 120
  if (nearBottom) fetchList()
}

onMounted(async () => {
  await Promise.all([loadCategories(), fetchList({ reset: true })])
})

function openArticle(a) {
  const id = a?.id
  if (!id) return
  router.push(`/article/${id}`)
}
</script>

<template>
  <div ref="scrollRootRef" class="page home" @scroll.passive="onScroll">
    <header class="hero">
      <div class="kicker">EDITORIAL FEED</div>
      <h1 class="page-title">今日上版</h1>
      <p class="subtle">精选内容实时上新，VIP 文章支持单篇付费或会员解锁。</p>
      <div class="hero-meta">
        <span>当前分类 {{ categories.length }} 个</span>
        <span>本页已加载 {{ state.list.length }} 篇</span>
      </div>
    </header>

    <div ref="feedAnchorRef" class="cats paper-card" role="tablist" aria-label="Categories">
      <button
        v-for="c in categories"
        :key="c.id"
        class="chip"
        :class="{ on: c.id === activeCategoryId }"
        @click="changeCategory(c.id)"
        type="button"
      >
        {{ c.name }}
      </button>
      <div v-if="state.loadingCats" class="cat-loading">分类加载中…</div>
    </div>

    <FloatingSphereField
      v-if="hasFloating"
      class="rise-in"
      title="热款文章"
      kicker="HOT"
      :subtitle="activeCategoryName ? `当前分类 · 点赞 TOP6：${activeCategoryName}` : '当前已加载文章中点赞前 6 篇'"
      :items="floatingArticles"
      :getKey="(a) => a.id"
      :getMetric="readLikeCount"
      :minSize="92"
      :maxSize="210"
      :maxItems="6"
      @select="openArticle"
      @centerClick="scrollToFeed"
    >
      <template #node="{ item, metric, t }">
        <div class="float-article" :class="{ 'is-vip': item.visible === 'vip' }">
          <img v-if="item.coverUrl" class="bg" :src="item.coverUrl" alt="" loading="lazy" decoding="async" />
          <div v-if="item.visible === 'vip'" class="vip-corner" aria-label="VIP专享">
            <span class="vip-corner__band">VIP专享</span>
          </div>
          <div class="top">
            <div class="cap">{{ item.categoryName || '文章' }}</div>
            <div class="likes">❤ {{ readLikeCount(item) }}</div>
          </div>
          <div class="title">{{ item.title }}</div>
          <div class="sub">
            <span class="author">{{ item.authorName || '' }}</span>
            <span v-if="item.visible === 'vip' && Number(item.price) > 0" class="price">¥{{ item.price }}</span>
          </div>
          <div class="glow" :style="{ opacity: String(0.18 + 0.25 * t) }" aria-hidden="true" />
        </div>
      </template>
    </FloatingSphereField>

    <section v-else-if="state.loaded && !state.loading" class="empty paper-card rise-in">
      <h3>这里还没有内容</h3>
      <p v-if="state.errorText">{{ state.errorText }}</p>
      <p v-else>换个分类看看，或稍后再来。</p>
    </section>

    <div class="footer">
      <div v-if="state.loading" class="loading">加载中…</div>
      <div v-else-if="state.errorText" class="end">加载失败，请稍后重试</div>
      <div v-else-if="!state.hasMore && hasArticles" class="end">已展示全部内容</div>
      <div v-else class="more">继续向下滚动加载更多漂浮文章</div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.home {
  height: 100svh;
  overflow: auto;
}

.hero {
  padding: 12px 2px 20px;
  position: relative;
}

.hero::after {
  content: '';
  position: absolute;
  left: -8%;
  right: -8%;
  bottom: 0;
  height: 1px;
  background: linear-gradient(90deg, transparent, rgba(239, 231, 214, 0.18) 40%, rgba(25, 179, 165, 0.25) 50%, rgba(239, 231, 214, 0.18) 60%, transparent);
  opacity: 0.85;
  pointer-events: none;
}

.kicker {
  font-family: var(--font-ui);
  letter-spacing: 0.14em;
  font-size: 12px;
  color: rgba(252, 244, 220, 0.94);
  display: inline-flex;
  padding: 7px 12px;
  border-radius: 999px;
  background: linear-gradient(135deg, rgba(242, 196, 109, 0.14), rgba(25, 179, 165, 0.08));
  border: 1px solid rgba(242, 196, 109, 0.35);
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.28), 0 0 0 1px rgba(255, 255, 255, 0.04) inset;
}

.hero-meta {
  margin-top: 12px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;

  span {
    padding: 5px 11px;
    border-radius: var(--radius-pill);
    border: 1px solid rgba(239, 231, 214, 0.12);
    background: rgba(12, 14, 18, 0.55);
    color: var(--text-dim);
    font-size: 12px;
    font-family: var(--font-ui);
    letter-spacing: 0.08em;
    box-shadow: 0 1px 0 rgba(255, 255, 255, 0.03) inset;
  }
}

.cats {
  display: flex;
  gap: 10px;
  overflow: auto;
  padding: 14px;
  scrollbar-width: none;
  margin-bottom: 16px;
}

.cats::-webkit-scrollbar {
  display: none;
}

.chip {
  border: 1px solid rgba(239, 231, 214, 0.14);
  background: linear-gradient(180deg, rgba(22, 24, 32, 0.75), rgba(14, 15, 20, 0.72));
  color: rgba(239, 231, 214, 0.82);
  border-radius: 999px;
  padding: 9px 14px;
  cursor: pointer;
  font-family: var(--font-ui);
  letter-spacing: 0.1em;
  white-space: nowrap;
  transition: transform 200ms var(--motion-ease), background 200ms var(--motion-ease), border-color 200ms var(--motion-ease),
    box-shadow 200ms var(--motion-ease);

  &:hover {
    transform: translateY(-2px);
    border-color: rgba(239, 231, 214, 0.22);
    background: linear-gradient(180deg, rgba(28, 30, 40, 0.88), rgba(18, 20, 26, 0.82));
    box-shadow: 0 14px 28px rgba(0, 0, 0, 0.35);
  }

  &.on {
    border-color: rgba(25, 179, 165, 0.48);
    background: linear-gradient(180deg, rgba(25, 179, 165, 0.2), rgba(25, 179, 165, 0.08));
    color: rgba(252, 248, 238, 0.96);
    box-shadow: 0 0 24px rgba(25, 179, 165, 0.12), inset 0 1px 0 rgba(255, 255, 255, 0.06);
  }
}

.cat-loading {
  margin-left: auto;
  align-self: center;
  color: var(--text-dim);
  font-size: 12px;
  font-family: var(--font-ui);
}


.float-article {
  width: 100%;
  height: 100%;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  position: relative;
  overflow: hidden;
  border-radius: inherit;
}

.float-article .bg {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  opacity: 0.22;
  filter: saturate(0.92) contrast(1.02);
  transform: scale(1.06);
}

.float-article > * {
  position: relative;
  z-index: 1;
}

.float-article.is-vip .top {
  /* 小角标只占左上角尖角，略让出分类胶囊 */
  padding-left: 34px;
}

.float-article.is-vip .top,
.float-article.is-vip .title,
.float-article.is-vip .sub {
  /* 正文叠在缎带之上，避免斜条压到标题笔画（仍以缩小缎带为主） */
  z-index: 3;
}

.float-article .top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  font-size: 12px;
}

/* 左上角 45° 斜角缎带：小号裁剪区，尽量不侵入标题区 */
.float-article .vip-corner {
  position: absolute;
  top: 0;
  left: 0;
  z-index: 2;
  width: 44px;
  height: 44px;
  overflow: hidden;
  pointer-events: none;
}

.float-article .vip-corner__band {
  position: absolute;
  top: 9px;
  left: -17px;
  width: 72px;
  padding: 2px 0;
  text-align: center;
  transform: rotate(-45deg);
  transform-origin: center;
  font-family: var(--font-ui);
  font-size: 8px;
  line-height: 1;
  letter-spacing: 0.12px;
  color: rgba(22, 16, 10, 0.95);
  background: linear-gradient(90deg, #c99538, #f0c56a 50%, #dcb04a);
  border-top: 1px solid rgba(255, 244, 210, 0.5);
  border-bottom: 1px solid rgba(100, 70, 18, 0.35);
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.22);
  white-space: nowrap;
}

.float-article .cap {
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid rgba(25, 179, 165, 0.28);
  background: rgba(25, 179, 165, 0.12);
  color: rgba(239, 231, 214, 0.86);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 62%;
}

.float-article .likes {
  color: rgba(242, 196, 109, 0.95);
  white-space: nowrap;
}

.float-article .title {
  font-family: var(--font-title);
  font-weight: 400;
  letter-spacing: 0.6px;
  font-size: 16px;
  line-height: 1.25;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.float-article .sub {
  margin-top: auto;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-family: var(--font-ui);
  letter-spacing: 0.6px;
  font-size: 12px;
  color: rgba(239, 231, 214, 0.62);
}

.float-article .price {
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid rgba(240, 75, 58, 0.32);
  background: rgba(240, 75, 58, 0.12);
  color: rgba(240, 75, 58, 0.95);
}

.float-article .glow {
  position: absolute;
  inset: -40% -40%;
  pointer-events: none;
  background: radial-gradient(closest-side, rgba(239, 231, 214, 0.14), transparent 60%);
  mix-blend-mode: screen;
  transform: rotate(14deg) translateX(-8%);
}

.empty {
  padding: 32px 26px;
  text-align: center;

  h3 {
    margin: 0;
    font-family: var(--font-title);
    font-size: clamp(22px, 3vw, 28px);
    letter-spacing: 0.08em;
    color: rgba(252, 248, 238, 0.96);
    text-shadow: 0 16px 40px rgba(0, 0, 0, 0.35);
  }

  p {
    margin: 12px 0 0;
    color: var(--text-dim);
    font-family: var(--font-ui);
    letter-spacing: 0.08em;
  }
}

.footer {
  padding: 18px 0 6px;
  text-align: center;
  color: rgba(239, 231, 214, 0.55);
  font-family: var(--font-ui);
  letter-spacing: 0.1em;
}

</style>
