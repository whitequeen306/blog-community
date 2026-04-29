<script setup>
import { computed, onMounted, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import api, { shouldSilenceError } from '@/api'
import AuthorRankItem from '@/components/AuthorRankItem.vue'

/**
 * 关注页（需登录）
 * - 调用 /api/follow/list 获取关注作者列表
 * - 展示作者基础信息 + 代表作（最热门文章）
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
const router = useRouter()

async function fetchList({ reset = false } = {}) {
  if (state.loading) return
  if (!state.hasMore && !reset) return
  state.loading = true
  state.errorText = ''
  try {
    const page = reset ? 1 : state.page
    const { data } = await api.get('/follow/list', {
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

function openTopArticle(author) {
  if (!author?.topArticleId) return
  router.push(`/article/${author.topArticleId}`)
}

async function toggleFollow(author) {
  if (!author?.userId) return
  try {
    const { data } = await api.post('/follow/toggle', { targetUserId: author.userId })
    if (data.code !== 0) throw new Error(data.message || '操作失败')
    state.list = state.list.filter((item) => item.userId !== author.userId)
    ElMessage.success('已取消关注')
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '操作失败')
  }
}

onMounted(() => fetchList({ reset: true }))
</script>

<template>
  <div class="page following" @scroll.passive="onScroll">
    <header class="hero">
      <div class="kicker">FOLLOWING</div>
      <h1 class="page-title">你关注的作者</h1>
      <p class="subtle">关注列表优先缓存读取，并展示每位作者的代表作。</p>
      <div class="hero-meta">
        <span>当前已加载 {{ state.list.length }} 位</span>
        <span>每页 {{ state.size }} 条</span>
      </div>
    </header>

    <main v-if="hasItems" class="list">
      <section v-for="(a, idx) in state.list" :key="a.userId" class="author-card paper-card rise-in">
        <AuthorRankItem :author="a" :rank="idx + 1 + (state.page - 2) * state.size" @follow="toggleFollow" />
        <button
          v-if="a.topArticleId"
          class="top-article"
          type="button"
          @click="openTopArticle(a)"
        >
          代表作：{{ a.topArticleTitle || '点击查看文章' }}
        </button>
        <p v-else class="top-article muted">该作者暂未发布文章</p>
      </section>
    </main>

    <section v-else-if="state.loaded && !state.loading" class="empty paper-card rise-in">
      <h3>暂时还没有关注作者</h3>
      <p v-if="state.errorText">{{ state.errorText }}</p>
      <p v-else>去热门页关注几个作者，这里就会出现列表。</p>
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

.author-card {
  padding: 10px;
}

.top-article {
  margin-top: 10px;
  width: 100%;
  text-align: left;
  border: 1px solid var(--line);
  background: rgba(239, 231, 214, 0.06);
  color: var(--text-main);
  border-radius: var(--radius-md);
  padding: 10px 12px;
  cursor: pointer;
  font-family: var(--font-ui);
  letter-spacing: 0.4px;
}

.top-article.muted {
  cursor: default;
  color: var(--text-dim);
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
