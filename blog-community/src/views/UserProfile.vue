<script setup>
import { computed, onMounted, reactive, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import api, { shouldSilenceError } from '@/api'
import { useUserStore } from '@/stores/user'
import ArticleCard from '@/components/ArticleCard.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const state = reactive({
  loadingUser: false,
  loadingList: false,
  user: null,
  isSelf: false,
  isFollowing: false,
  followLoading: false,
  list: [],
  page: 1,
  size: 10,
  hasMore: true,
  relationVisible: false,
  relationTab: 'following',
  relationLoading: false,
  relations: {
    following: [],
    fans: [],
  },
})

const vipText = computed(() => (state.user?.vipStatus ? 'VIP' : '普通用户'))

async function loadUser() {
  const uid = route.params.id
  state.loadingUser = true
  try {
    const { data } = await api.get(`/user/profile/${uid}`)
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    state.user = data.data?.user || null
    state.isSelf = !!data.data?.isSelf
    state.isFollowing = !!data.data?.isFollowing
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载失败')
  } finally {
    state.loadingUser = false
  }
}

async function loadArticles({ reset = false } = {}) {
  if (state.loadingList) return
  if (!state.hasMore && !reset) return
  state.loadingList = true
  try {
    const uid = route.params.id
    const page = reset ? 1 : state.page
    const { data } = await api.get(`/article/user/${uid}`, {
      params: { page, size: state.size },
    })
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    const res = data.data || {}
    const next = res.list || []
    state.list = reset ? next : [...state.list, ...next]
    state.page = (res.page || page) + 1
    state.hasMore = !!res.hasMore
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载失败')
  } finally {
    state.loadingList = false
  }
}

async function toggleFollow() {
  if (state.isSelf || !state.user?.userId) return
  if (!userStore.isLogin) {
    ElMessage.warning('请先登录')
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (state.followLoading) return
  state.followLoading = true
  try {
    const { data } = await api.post('/follow/toggle', { targetUserId: state.user.userId })
    if (data.code !== 0) throw new Error(data.message || '操作失败')
    const following = !!data.data?.following
    state.isFollowing = following
    const currentFans = Number(state.user.fansCount || 0)
    state.user.fansCount = following ? currentFans + 1 : Math.max(0, currentFans - 1)
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '操作失败')
  } finally {
    state.followLoading = false
  }
}

function openRelationDialog(type) {
  state.relationTab = type
  state.relationVisible = true
  loadRelations(type)
}

async function loadRelations(type) {
  const uid = route.params.id
  state.relationLoading = true
  try {
    const { data } = await api.get(`/user/${uid}/${type}`, { params: { page: 1, size: 50 } })
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    state.relations[type] = data.data?.list || []
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载失败')
  } finally {
    state.relationLoading = false
  }
}

function openProfileById(uid) {
  if (!uid) return
  if (String(uid) === String(route.params.id)) return
  state.relationVisible = false
  router.push(`/user/${uid}`)
}

function onScroll(e) {
  const el = e.target
  if (!el) return
  const nearBottom = el.scrollTop + el.clientHeight >= el.scrollHeight - 120
  if (nearBottom) loadArticles()
}

onMounted(async () => {
  await Promise.all([loadUser(), loadArticles({ reset: true })])
})

watch(
  () => route.params.id,
  async (id, oldId) => {
    if (String(id ?? '') === String(oldId ?? '')) return
    state.user = null
    state.isSelf = false
    state.isFollowing = false
    state.list = []
    state.page = 1
    state.hasMore = true
    state.relationVisible = false
    state.relations.following = []
    state.relations.fans = []
    await loadUser()
    await loadArticles({ reset: true })
  },
)
</script>

<template>
  <div class="page profile" @scroll.passive="onScroll">
    <header class="paper-card head rise-in" v-if="state.user">
      <div class="top">
        <div class="av" :class="{ 'av-has-img': !!state.user.avatar }">
          <el-image
            v-if="state.user.avatar"
            class="av-img"
            :src="state.user.avatar"
            :preview-src-list="[state.user.avatar]"
            fit="cover"
            preview-teleported
            hide-on-click-modal
          >
            <template #error>
              <div class="fallback">U</div>
            </template>
          </el-image>
          <div v-else class="fallback">U</div>
        </div>
        <div class="who">
          <div class="name-row">
            <div class="name">{{ state.user.nickname || '未命名用户' }}</div>
            <span class="vip" :class="{ on: state.user.vipStatus }">{{ vipText }}</span>
          </div>
          <div class="intro">{{ state.user.intro || '这个人很神秘，什么也没写。' }}</div>
        </div>
      </div>

      <div class="stats">
        <div class="s"><div class="n">{{ state.user.likeCount || 0 }}</div><div class="k">获赞</div></div>
        <button type="button" class="s clickable" @click="openRelationDialog('following')"><div class="n">{{ state.user.followCount || 0 }}</div><div class="k">关注</div></button>
        <button type="button" class="s clickable" @click="openRelationDialog('fans')"><div class="n">{{ state.user.fansCount || 0 }}</div><div class="k">粉丝</div></button>
      </div>

      <div class="actions" v-if="!state.isSelf">
        <el-button :loading="state.followLoading" @click="toggleFollow" :type="state.isFollowing ? 'default' : 'primary'">
          {{ state.isFollowing ? '已关注' : '关注TA' }}
        </el-button>
      </div>
    </header>

    <el-dialog v-model="state.relationVisible" title="关系列表" width="min(92vw, 520px)" append-to-body destroy-on-close>
      <div class="relation-tabs">
        <button type="button" class="feed-tab" :class="{ on: state.relationTab === 'following' }" @click="state.relationTab='following'; loadRelations('following')">关注</button>
        <button type="button" class="feed-tab" :class="{ on: state.relationTab === 'fans' }" @click="state.relationTab='fans'; loadRelations('fans')">粉丝</button>
      </div>
      <div v-loading="state.relationLoading" class="relation-list">
        <button
          v-for="u in state.relations[state.relationTab]"
          :key="`${state.relationTab}-${u.userId}`"
          type="button"
          class="relation-item"
          @click="openProfileById(u.userId)"
        >
          <img class="relation-avatar" :src="u.avatar" alt="" />
          <div class="relation-meta">
            <div class="relation-name">{{ u.nickname }}</div>
            <div class="relation-intro">{{ u.intro || '这个人很神秘。' }}</div>
          </div>
          <span v-if="u.vipStatus" class="vip-mini">VIP</span>
        </button>
        <div v-if="!state.relationLoading && !(state.relations[state.relationTab] || []).length" class="relation-empty">暂无数据</div>
      </div>
    </el-dialog>

    <section class="section">
      <div class="sec-head">
        <div class="h">TA 发布的文章</div>
        <div class="cap">POSTS</div>
      </div>
      <div class="list">
        <ArticleCard v-for="a in state.list" :key="a.id" :article="a" :twoColumn="false" />
      </div>
      <div class="foot">
        <span v-if="state.loadingList">加载中…</span>
        <span v-else-if="!state.hasMore">到底了</span>
        <span v-else>下拉继续加载</span>
      </div>
    </section>
  </div>
</template>

<style scoped lang="scss">
.profile { height: 100svh; overflow: auto; padding-bottom: 100px; }
.head { padding: 16px; margin-top: 8px; }
.top { display: grid; grid-template-columns: 78px 1fr; gap: 14px; align-items: center; }
.av { width: 78px; height: 78px; border-radius: 26px; overflow: hidden; border: 1px solid rgba(239,231,214,.18); background: rgba(0,0,0,.18); }
.av.av-has-img {
  cursor: zoom-in;
}
.av :deep(.el-image) {
  width: 100%;
  height: 100%;
  display: block;
}
.av :deep(.el-image__inner) {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.av-img {
  width: 100%;
  height: 100%;
}
.fallback { width: 100%; height: 100%; display: grid; place-items: center; font-family: var(--font-ui); color: rgba(239,231,214,.6); }
.name-row { display: flex; gap: 10px; align-items: baseline; }
.name { font-family: var(--font-title); font-size: 26px; }
.vip { font-family: var(--font-ui); font-size: 12px; padding: 6px 10px; border-radius: 999px; border: 1px solid rgba(239,231,214,.18); background: rgba(239,231,214,.06); color: rgba(239,231,214,.75); }
.vip.on { border-color: rgba(242,196,109,.35); background: rgba(242,196,109,.1); color: rgba(242,196,109,.95); }
.intro { margin-top: 4px; color: rgba(239,231,214,.66); font-size: 13px; }
.stats { margin-top: 14px; display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }
.s { border: 1px solid rgba(239,231,214,.12); border-radius: 16px; padding: 10px; background: rgba(0,0,0,.16); text-align: center; }
.s.clickable { cursor: pointer; }
.n { font-family: var(--font-ui); font-size: 20px; color: rgba(239,231,214,.9); }
.k { margin-top: 2px; font-family: var(--font-ui); font-size: 12px; color: rgba(239,231,214,.6); }
.actions { margin-top: 12px; display: flex; justify-content: flex-end; }
.section { margin-top: 12px; }
.sec-head { display: flex; align-items: baseline; justify-content: space-between; padding: 6px 4px 10px; }
.h { font-family: var(--font-title); letter-spacing: .8px; font-size: 22px; }
.cap { font-family: var(--font-ui); letter-spacing: 1.8px; font-size: 12px; color: rgba(239,231,214,.6); }
.list { display: grid; gap: 12px; }
.foot { padding: 14px 0 6px; text-align: center; color: rgba(239,231,214,.6); font-family: var(--font-ui); letter-spacing: .8px; }

.relation-tabs { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin-bottom: 10px; }
.relation-list { min-height: 120px; display: grid; gap: 8px; }
.relation-item { border: 1px solid var(--line); background: rgba(16,18,25,.7); border-radius: var(--radius-md); padding: 8px 10px; display: grid; grid-template-columns: 42px 1fr auto; align-items: center; gap: 10px; text-align: left; cursor: pointer; }
.relation-avatar { width: 42px; height: 42px; border-radius: 12px; object-fit: cover; }
.relation-name { font-family: var(--font-title); }
.relation-intro { margin-top: 2px; color: var(--text-dim); font-size: 12px; }
.vip-mini { padding: 4px 8px; border-radius: 999px; border: 1px solid rgba(242,196,109,.35); background: rgba(242,196,109,.1); color: rgba(242,196,109,.95); font-size: 12px; }
.relation-empty { text-align: center; color: var(--text-dim); padding: 16px 0; }
</style>
