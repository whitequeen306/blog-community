<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import api, { shouldSilenceError } from '@/api'
import { useUserStore } from '@/stores/user'
import AuthorRankItem from '@/components/AuthorRankItem.vue'
import LoginModal from '@/components/LoginModal.vue'

/**
 * 热门页（游客可访问）
 * - 热门作者榜：/api/hot/authors?limit=10
 *   - 关注：未登录弹出登录弹窗；已登录 /api/follow/toggle
 * - VIP 限时秒杀：/api/seckill/list
 *   - 抢购：
 *     - 未登录 -> 登录弹窗
 *     - 已登录 -> /api/seckill/execute
 */

const user = useUserStore()

const state = reactive({
  loadingAuthors: false,
  loadingSeckill: false,
  authors: [],
  seckills: [],
  followLoadingId: 0,
  buyLoadingId: 0,
  loaded: false,
  errorText: '',
})

const showLogin = ref(false)
const pendingAction = ref(null)
const nowTs = ref(Date.now())
let timer = null

function requireLoginThen(action) {
  pendingAction.value = action
  showLogin.value = true
}

async function onLoginSuccess() {
  const act = pendingAction.value
  pendingAction.value = null
  if (typeof act === 'function') await act()
}

async function loadAuthors() {
  state.loadingAuthors = true
  state.errorText = ''
  try {
    const { data } = await api.get('/hot/authors', { params: { limit: 10 } })
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    state.authors = data.data?.list || []
  } catch (e) {
    if (shouldSilenceError(e)) return
    state.errorText = e?.message || '加载失败'
    ElMessage.error(state.errorText)
  } finally {
    state.loadingAuthors = false
  }
}

async function loadSeckill() {
  state.loadingSeckill = true
  state.errorText = ''
  try {
    const { data } = await api.get('/seckill/list')
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    state.seckills = data.data?.list || []
  } catch (e) {
    if (shouldSilenceError(e)) return
    state.errorText = e?.message || '加载失败'
    ElMessage.error(state.errorText)
  } finally {
    state.loadingSeckill = false
  }
}

async function toggleFollow(author) {
  if (!user.isLogin) {
    ElMessage.warning('请先登录')
    return requireLoginThen(() => toggleFollow(author))
  }
  if (state.followLoadingId) return
  state.followLoadingId = author.userId
  try {
    const { data } = await api.post('/follow/toggle', { targetUserId: author.userId })
    if (data.code !== 0) throw new Error(data.message || '操作失败')
    author.following = !!data.data?.following
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '操作失败')
  } finally {
    state.followLoadingId = 0
  }
}

async function buy(item) {
  if (!user.isLogin) {
    ElMessage.warning('请先登录')
    return requireLoginThen(() => buy(item))
  }
  if (item.purchased || item.stock <= 0 || isSeckillEnded(item) || isSeckillNotStarted(item)) return
  if (state.buyLoadingId) return
  state.buyLoadingId = item.voucherId
  try {
    const { data } = await api.post('/seckill/execute', { voucherId: item.voucherId })
    if (data.code !== 0) throw new Error(data.message || '抢购失败')
    item.stock = data.data?.left ?? Math.max(0, item.stock - 1)
    item.purchased = true
    ElMessage.success('抢购成功')
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '抢购失败')
  } finally {
    state.buyLoadingId = 0
  }
}

function leftMs(item) {
  const end = Number(item?.endsAt || 0)
  if (!end) return 0
  return Math.max(0, end - nowTs.value)
}

function isSeckillEnded(item) {
  return leftMs(item) <= 0
}

function isSeckillNotStarted(item) {
  return Number(item?.beginAt || 0) > nowTs.value
}

function isPurchased(item) {
  return !!item?.purchased
}

function countdownText(item) {
  if ((Number(item?.stock || 0)) <= 0) return '已抢光'
  const end = Number(item?.endsAt || 0)
  if (!end) return '时间待定'
  const diff = leftMs(item)
  if (diff <= 0) return '已结束'
  const sec = Math.floor(diff / 1000)
  const h = Math.floor(sec / 3600)
  const m = Math.floor((sec % 3600) / 60)
  const s = sec % 60
  if (h > 0) return `剩余 ${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
  return `剩余 ${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
}

onMounted(async () => {
  await Promise.all([loadAuthors(), loadSeckill()])
  state.loaded = true
  timer = setInterval(() => {
    nowTs.value = Date.now()
  }, 1000)
})

onBeforeUnmount(() => {
  if (timer) clearInterval(timer)
  timer = null
})
</script>

<template>
  <div class="page hot">
    <header class="hero">
      <div class="kicker">HOT</div>
      <h1 class="page-title">热度看板</h1>
      <p class="subtle">游客可浏览榜单与秒杀商品；关注与抢购需登录。</p>
      <div class="hero-meta">
        <span>作者榜 {{ state.authors.length }} 位</span>
        <span>秒杀商品 {{ state.seckills.length }} 件</span>
      </div>
    </header>

    <section class="paper-card block rise-in">
      <div class="block-head">
        <div class="h">热门作者榜</div>
        <div class="cap">TOP 10</div>
      </div>
      <div class="list">
        <AuthorRankItem
          v-for="(a, idx) in state.authors"
          :key="a.userId"
          :author="a"
          :rank="idx + 1"
          :loading="state.followLoadingId === a.userId"
          @follow="toggleFollow"
        />
      </div>
      <div v-if="state.loaded && !state.loadingAuthors && !state.authors.length" class="empty">暂无热门作者数据</div>
      <div v-if="state.loadingAuthors" class="foot">加载中…</div>
    </section>

    <section class="paper-card block rise-in delayed">
      <div class="block-head">
        <div class="h">限时秒杀</div>
        <div class="cap">FLASH</div>
      </div>

      <div class="seckill">
        <div v-for="s in state.seckills" :key="s.voucherId" class="item">
          <div class="info">
            <div class="top">
              <div class="vip-badge">HOT</div>
              <div class="t">{{ s.title }}</div>
            </div>
            <div class="d">{{ s.desc }}</div>
            <div class="price">
              <span class="p">¥{{ s.price }}</span>
              <span class="o">¥{{ s.originalPrice }}</span>
              <span class="s">库存 {{ s.stock }}</span>
            </div>
            <div class="countdown">{{ countdownText(s) }}</div>
          </div>
          <el-button
            class="buy"
            :class="{ bought: isPurchased(s) }"
            type="primary"
            :disabled="isPurchased(s) || s.stock <= 0 || isSeckillEnded(s) || isSeckillNotStarted(s)"
            :loading="state.buyLoadingId === s.voucherId"
            @click="buy(s)"
          >
            {{ isPurchased(s) ? '已抢购' : (isSeckillEnded(s) ? '已结束' : (s.stock <= 0 ? '已抢光' : (isSeckillNotStarted(s) ? '未开始' : '抢购'))) }}
          </el-button>
        </div>
      </div>
      <div v-if="state.loaded && !state.loadingSeckill && !state.seckills.length" class="empty">暂无秒杀活动</div>
      <div v-if="state.loadingSeckill" class="foot">加载中…</div>
    </section>

    <LoginModal v-model="showLogin" :onSuccess="onLoginSuccess" />
  </div>
</template>

<style scoped lang="scss">
.hot {
  padding-bottom: 100px;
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
  border-radius: var(--radius-pill);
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

.block {
  padding: 16px;
  margin-bottom: 12px;
}

.delayed {
  animation-delay: 90ms;
}

.block-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding: 4px 4px 12px;
  border-bottom: 1px solid var(--line-2);
}

.h {
  font-family: var(--font-title);
  letter-spacing: 0.8px;
  font-size: 22px;
}

.cap {
  font-family: var(--font-ui);
  letter-spacing: 1.8px;
  font-size: 12px;
  color: rgba(239, 231, 214, 0.6);
}

.list {
  display: grid;
  grid-template-columns: 1fr;
  gap: 10px;
  padding-top: 12px;
}

.seckill {
  display: grid;
  grid-template-columns: 1fr;
  gap: 10px;
  padding-top: 12px;
}

.item {
  display: grid;
  grid-template-columns: 1fr auto;
  align-items: center;
  gap: 12px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: var(--surface-1);
  padding: 10px;
}

.top {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.vip-badge {
  font-family: var(--font-ui);
  letter-spacing: 1.2px;
  font-size: 11px;
  padding: 4px 8px;
  border-radius: 999px;
  border: 1px solid rgba(242, 196, 109, 0.35);
  background: rgba(242, 196, 109, 0.1);
  color: rgba(242, 196, 109, 0.95);
  flex: none;
}

.t {
  font-family: var(--font-title);
  letter-spacing: 0.6px;
  font-size: 18px;
}

.d {
  margin-top: 3px;
  color: rgba(239, 231, 214, 0.66);
  font-size: 13px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.countdown {
  margin-top: 6px;
  font-family: var(--font-ui);
  letter-spacing: 0.6px;
  color: rgba(25, 179, 165, 0.92);
  font-size: 12px;
}

.price {
  margin-top: 8px;
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.p {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  color: rgba(242, 196, 109, 0.95);
  font-size: 18px;
}

.o {
  color: rgba(239, 231, 214, 0.5);
  text-decoration: line-through;
  font-size: 12px;
}

.s {
  margin-left: auto;
  font-family: var(--font-ui);
  letter-spacing: 0.6px;
  color: rgba(239, 231, 214, 0.6);
  font-size: 12px;
}

.buy {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
}

.empty {
  margin-top: 12px;
  border: 1px dashed var(--line);
  border-radius: var(--radius-md);
  padding: 14px 12px;
  text-align: center;
  color: var(--text-dim);
  font-family: var(--font-ui);
  letter-spacing: 0.7px;
}

.buy.bought {
  border-color: rgba(242, 196, 109, 0.32);
  background: rgba(242, 196, 109, 0.14);
  color: rgba(242, 196, 109, 0.96);
}

.buy.bought.is-disabled,
.buy.bought:disabled {
  border-color: rgba(242, 196, 109, 0.28);
  background: rgba(242, 196, 109, 0.12);
  color: rgba(242, 196, 109, 0.9);
  opacity: 1;
}

.foot {
  padding: 12px 0 2px;
  text-align: center;
  color: rgba(239, 231, 214, 0.6);
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
}

@media (max-width: 520px) {
  .item {
    grid-template-columns: 1fr;
    grid-template-rows: auto auto;
  }
  .buy {
    grid-column: 1 / -1;
    justify-self: stretch;
  }
}
</style>
