<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import api, { shouldSilenceError } from '@/api'
import ArticleCard from '@/components/ArticleCard.vue'

/**
 * 首页（游客可访问）
 * - 顶部分类：/api/category/list（若无则前端写死）
 * - 文章瀑布流两列：/api/article/list
 * - 下拉加载更多
 */

const categories = ref([])
const activeCategoryId = ref(0)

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
    state.list = reset ? next.map(({ image, coverUrl, ...rest }) => rest) : [...state.list, ...next.map(({ image, coverUrl, ...rest }) => rest)]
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
  await loadCategories()
  await fetchList({ reset: true })
})
</script>

<template>
  <div class="page home" @scroll.passive="onScroll">
    <header class="hero">
      <div class="kicker">EDITORIAL FEED</div>
      <h1 class="page-title">今日上版</h1>
      <p class="subtle">精选内容实时上新，VIP 文章支持单篇付费或会员解锁。</p>
      <div class="hero-meta">
        <span>当前分类 {{ categories.length }} 个</span>
        <span>本页已加载 {{ state.list.length }} 篇</span>
      </div>
    </header>

    <div class="cats paper-card" role="tablist" aria-label="Categories">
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

    <main v-if="hasArticles" class="grid">
      <ArticleCard v-for="a in state.list" :key="a.id" :article="a" :twoColumn="true" />
    </main>

    <section v-else-if="state.loaded && !state.loading" class="empty paper-card rise-in">
      <h3>这里还没有内容</h3>
      <p v-if="state.errorText">{{ state.errorText }}</p>
      <p v-else>换个分类看看，或稍后再来。</p>
    </section>

    <div class="footer">
      <div v-if="state.loading" class="loading">加载中…</div>
      <div v-else-if="state.errorText" class="end">加载失败，请稍后重试</div>
      <div v-else-if="!state.hasMore && hasArticles" class="end">已展示全部内容</div>
      <div v-else class="more">下拉继续加载</div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.home {
  height: 100svh;
  overflow: auto;
}

.hero {
  padding: 8px 2px 14px;
}

.kicker {
  font-family: var(--font-ui);
  letter-spacing: 2px;
  font-size: 12px;
  color: rgba(242, 196, 109, 0.9);
  display: inline-flex;
  padding: 6px 10px;
  border-radius: 999px;
  background: rgba(242, 196, 109, 0.08);
  border: 1px solid rgba(242, 196, 109, 0.28);
}

.hero-meta {
  margin-top: 10px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;

  span {
    padding: 4px 10px;
    border-radius: var(--radius-pill);
    border: 1px solid var(--line);
    background: rgba(239, 231, 214, 0.05);
    color: var(--text-dim);
    font-size: 12px;
    font-family: var(--font-ui);
    letter-spacing: 0.6px;
  }
}

.cats {
  display: flex;
  gap: 10px;
  overflow: auto;
  padding: 12px;
  scrollbar-width: none;
  margin-bottom: 14px;
}

.cats::-webkit-scrollbar {
  display: none;
}

.chip {
  border: 1px solid rgba(239, 231, 214, 0.16);
  background: rgba(16, 18, 25, 0.65);
  color: rgba(239, 231, 214, 0.78);
  border-radius: 999px;
  padding: 8px 12px;
  cursor: pointer;
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  white-space: nowrap;
  transition: transform 180ms ease, background 180ms ease, border-color 180ms ease;

  &:hover {
    transform: translateY(-1px);
    background: rgba(239, 231, 214, 0.08);
  }

  &.on {
    border-color: rgba(25, 179, 165, 0.42);
    background: rgba(25, 179, 165, 0.12);
    color: rgba(239, 231, 214, 0.92);
  }
}

.cat-loading {
  margin-left: auto;
  align-self: center;
  color: var(--text-dim);
  font-size: 12px;
  font-family: var(--font-ui);
}

.grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  padding-bottom: 6px;
}

.empty {
  padding: 26px;
  text-align: center;

  h3 {
    margin: 0;
    font-family: var(--font-title);
    font-size: 24px;
    letter-spacing: 0.8px;
  }

  p {
    margin: 10px 0 0;
    color: var(--text-dim);
    font-family: var(--font-ui);
    letter-spacing: 0.7px;
  }
}

.footer {
  padding: 14px 0 4px;
  text-align: center;
  color: rgba(239, 231, 214, 0.6);
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
}

@media (max-width: 860px) {
  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
