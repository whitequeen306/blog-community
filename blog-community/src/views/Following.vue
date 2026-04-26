<script setup>
import { computed, onMounted, reactive } from 'vue'
import { ElMessage } from 'element-plus'

import api, { shouldSilenceError } from '@/api'
import ArticleCard from '@/components/ArticleCard.vue'

/**
 * 关注页（需登录）
 * - 调用 /api/article/following 获取关注作者的文章
 * - 单列瀑布流，下拉加载更多
 */

const state = reactive({
  list: [],
  page: 1,
  size: 10,
  hasMore: true,
  loading: false,
  loaded: false,
  errorText: '',
})

const hasItems = computed(() => state.list.length > 0)

async function fetchList({ reset = false } = {}) {
  if (state.loading) return
  if (!state.hasMore && !reset) return
  state.loading = true
  state.errorText = ''
  try {
    const page = reset ? 1 : state.page
    const { data } = await api.get('/article/following', {
      params: { page, size: state.size },
    })
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    const res = data.data
    const next = res.list || []
    state.list = reset ? next : [...state.list, ...next]
    state.page = (res.page || page) + 1
    state.hasMore = !!res.hasMore
  } catch (e) {
    if (shouldSilenceError(e)) return
    state.errorText = e?.message || '加载失败'
    ElMessage.error(state.errorText)
    if (reset) state.hasMore = false
  } finally {
    state.loaded = true
    state.loading = false
  }
}

function onScroll(e) {
  const el = e.target
  if (!el) return
  const nearBottom = el.scrollTop + el.clientHeight >= el.scrollHeight - 120
  if (nearBottom) fetchList()
}

onMounted(() => fetchList({ reset: true }))
</script>

<template>
  <div class="page following" @scroll.passive="onScroll">
    <header class="hero">
      <div class="kicker">FOLLOWING</div>
      <h1 class="page-title">你关注的更新</h1>
      <p class="subtle">这里汇集你关注作者的最新文章。</p>
      <div class="hero-meta">
        <span>当前已加载 {{ state.list.length }} 篇</span>
        <span>每页 {{ state.size }} 条</span>
      </div>
    </header>

    <main v-if="hasItems" class="list">
      <ArticleCard v-for="a in state.list" :key="a.id" :article="a" :twoColumn="false" />
    </main>

    <section v-else-if="state.loaded && !state.loading" class="empty paper-card rise-in">
      <h3>暂时还没有关注动态</h3>
      <p v-if="state.errorText">{{ state.errorText }}</p>
      <p v-else>去热门页关注几个作者，这里就会滚动更新。</p>
    </section>

    <div class="footer">
      <div v-if="state.loading" class="loading">加载中…</div>
      <div v-else-if="state.errorText" class="end">加载失败，请稍后重试</div>
      <div v-else-if="!state.hasMore && hasItems" class="end">已展示全部动态</div>
      <div v-else class="more">下拉继续加载</div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.following {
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
  color: rgba(25, 179, 165, 0.95);
  display: inline-flex;
  padding: 6px 10px;
  border-radius: var(--radius-pill);
  background: rgba(25, 179, 165, 0.08);
  border: 1px solid rgba(25, 179, 165, 0.24);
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

.list {
  display: grid;
  grid-template-columns: 1fr;
  gap: 12px;
}

.empty {
  padding: 28px 20px;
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
</style>
