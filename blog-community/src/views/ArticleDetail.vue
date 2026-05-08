<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { marked } from 'marked'
import hljs from 'highlight.js'
import 'highlight.js/styles/github-dark.css'
import { Lock } from '@element-plus/icons-vue'

import api, { shouldSilenceError } from '@/api'
import { useUserStore } from '@/stores/user'
import LoginModal from '@/components/LoginModal.vue'

/**
 * 文章详情（游客可访问）
 * - marked + highlight.js 渲染 Markdown
 * - 点赞：未登录 -> 登录弹窗；已登录 -> /api/like/toggle
 * - 关注作者：未登录 -> 登录弹窗；已登录 -> /api/follow/toggle
 * - VIP 文章处理：visible='vip' 且非 VIP -> 内容模糊遮罩 + 提示“该文章仅 VIP 用户可读”
 *
 * 游客访问策略（重要）：
 * - 游客可看普通文章；VIP 文章内容模糊显示
 * - 游客不可点赞/关注（点击弹窗提示登录）
 */

const route = useRoute()
const router = useRouter()
const user = useUserStore()

const state = reactive({
  loading: false,
  article: null,
  liked: false,
  following: false,
  likeLoading: false,
  followLoading: false,
  deleteLoading: false,
  showDeleteConfirm: false,
})

const showLogin = ref(false)
const pendingAction = ref(null)

/** 单篇解锁支付弹窗（与个人页 VIP 支付页同源交互） */
const purchaseVisible = ref(false)
const purchaseLoading = ref(false)
const purchasePaying = ref(false)
const purchaseBasePrice = ref(0)
const purchaseTitleHint = ref('')
const purchaseCoupons = ref([])
const selectedPurchaseVoucherId = ref(null)

const purchaseDiscount = computed(() => {
  const c = purchaseCoupons.value.find((x) => String(x.voucherId) === String(selectedPurchaseVoucherId.value))
  const n = Number(c?.discountAmount ?? 0)
  const raw = Number.isFinite(n) ? n : 0
  const base = Number(purchaseBasePrice.value || 0)
  return Math.min(base, Math.max(0, raw))
})

const purchasePayAmount = computed(() => Math.max(0, Number(purchaseBasePrice.value || 0) - purchaseDiscount.value))

const authorImgOk = ref(true)

// marked v9+ no longer supports a "highlight" option.
// Use a renderer override to inject highlight.js output.
const renderer = new marked.Renderer()
renderer.code = (code, infostring) => {
  const lang = (infostring || '').match(/\S*/)?.[0] || ''
  const language = lang && hljs.getLanguage(lang) ? lang : 'plaintext'
  const highlighted = hljs.highlight(code, { language }).value
  return `<pre><code class="hljs language-${language}">${highlighted}</code></pre>`
}

marked.setOptions({ gfm: true, breaks: true, renderer })

const html = computed(() => marked.parse(state.article?.content || ''))

const isAuthorViewingOwnArticle = computed(() => {
  const articleAuthorId = state.article?.authorId
  const currentUserId = user.userId
  if (articleAuthorId == null || currentUserId == null) return false
  return String(articleAuthorId) === String(currentUserId)
})

const isVipLocked = computed(() => {
  const a = state.article
  if (!a) return false
  return a.vipLocked === true
})

function makeVipPreviewMarkdown(md) {
  const raw = String(md || '')
  if (!raw.trim()) return ''

  // Keep a small readable preview, and ensure fenced code blocks are closed.
  const MAX_LINES = 18
  const MAX_CHARS = 900

  const lines = raw.split(/\r?\n/)
  const out = []
  let chars = 0
  let fenceOpen = false

  for (const line of lines) {
    out.push(line)
    chars += line.length + 1
    if (/^\s*```/.test(line)) fenceOpen = !fenceOpen
    if (out.length >= MAX_LINES || chars >= MAX_CHARS) break
  }

  if (fenceOpen) out.push('```')

  out.push('')
  out.push('> 仅展示部分内容，解锁后可阅读全文。')
  out.push('')

  return out.join('\n')
}

const publishedText = computed(() => {
  const t = Number(state.article?.publishedAt || 0)
  if (!t) return ''
  const d = new Date(t)
  const yyyy = d.getFullYear()
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const dd = String(d.getDate()).padStart(2, '0')
  return `${yyyy}-${mm}-${dd}`
})

async function load() {
  const id = route.params.id
  state.loading = true
  try {
    authorImgOk.value = true
    const { data } = await api.get(`/article/detail/${id}`)
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    const a = data.data?.article

    const { image, coverUrl, ...rest } = a
    // If viewer is not VIP, only keep a preview to avoid rendering full content.
    if (rest.vipLocked) {
      rest.content = makeVipPreviewMarkdown(rest.content)
    }
    state.article = rest
    state.liked = !!a?.liked
    state.following = !!a?.following
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载失败')
  } finally {
    state.loading = false
  }
}

function onClickUnlock() {
  if (!user.isLogin) {
    ElMessage.warning('请先登录')
    return requireLoginThen(load)
  }
  ElMessage.info('你可以开通VIP，或使用单篇付费解锁')
  router.push('/hot')
}

async function openPurchaseDialog() {
  if (!state.article?.id) return
  if (!user.isLogin) {
    ElMessage.warning('请先登录')
    return requireLoginThen(openPurchaseDialog)
  }
  purchaseVisible.value = true
  purchaseLoading.value = true
  selectedPurchaseVoucherId.value = null
  purchaseCoupons.value = []
  purchaseTitleHint.value = state.article.title || ''
  try {
    const { data } = await api.get(`/article/purchase/options/${state.article.id}`)
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    const d = data.data || {}
    if (d.needNotPay) {
      purchaseVisible.value = false
      ElMessage.success(d.reason === 'vip' ? '你已是 VIP，本篇可直接阅读' : '你是本文作者，无需购买')
      await load()
      return
    }
    if (d.alreadyPurchased) {
      purchaseVisible.value = false
      ElMessage.success('你已购买过本篇')
      await load()
      return
    }
    purchaseBasePrice.value = Number(d.basePrice ?? 0)
    purchaseTitleHint.value = d.articleTitle || purchaseTitleHint.value
    purchaseCoupons.value = Array.isArray(d.coupons) ? d.coupons : []
  } catch (e) {
    purchaseVisible.value = false
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载失败')
  } finally {
    purchaseLoading.value = false
  }
}

async function confirmPayPurchase() {
  if (!state.article?.id || purchasePaying.value) return
  purchasePaying.value = true
  try {
    const body = {}
    if (selectedPurchaseVoucherId.value != null && selectedPurchaseVoucherId.value !== '') {
      body.voucherId = selectedPurchaseVoucherId.value
    }
    const { data } = await api.post(`/article/purchase/${state.article.id}`, body)
    if (data.code !== 0) throw new Error(data.message || '支付失败')
    const paid = Number(data.data?.paidAmount ?? data.data?.price ?? 0)
    const used = !!data.data?.couponApplied
    ElMessage.success(
      used
        ? `支付成功（实付 ¥${paid.toFixed(2)}，已使用优惠券），已解锁本篇`
        : `支付成功（实付 ¥${paid.toFixed(2)}），已解锁本篇`,
    )
    purchaseVisible.value = false
    await load()
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '支付失败')
  } finally {
    purchasePaying.value = false
  }
}

function goEditArticle() {
  if (!state.article?.id) return
  router.push({ path: '/publish', query: { editId: String(state.article.id) } })
}

function askDeleteArticle() {
  state.showDeleteConfirm = !state.showDeleteConfirm
}

function cancelDeleteArticle() {
  state.showDeleteConfirm = false
}

async function confirmDeleteArticle() {
  if (!state.article?.id) return
  if (state.deleteLoading) return
  state.deleteLoading = true
  try {
    const { data } = await api.delete(`/article/delete/${state.article.id}`)
    if (data.code !== 0) throw new Error(data.message || '删除失败')
    state.showDeleteConfirm = false
    ElMessage.success('删除成功')
    router.replace('/profile')
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '删除失败')
  } finally {
    state.deleteLoading = false
  }
}

function requireLoginThen(action) {
  pendingAction.value = action
  showLogin.value = true
}

async function onLoginSuccess() {
  const act = pendingAction.value
  pendingAction.value = null
  if (typeof act === 'function') {
    await act()
  }
}

async function toggleLike() {
  if (!state.article) return
  if (!user.isLogin) {
    ElMessage.warning('请先登录')
    return requireLoginThen(toggleLike)
  }
  if (state.likeLoading) return
  state.likeLoading = true
  try {
    const { data } = await api.post('/like/toggle', { articleId: state.article.id })
    if (data.code !== 0) throw new Error(data.message || '操作失败')
    state.liked = !!data.data?.liked
    state.article.likeCount = data.data?.likeCount ?? state.article.likeCount
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '操作失败')
  } finally {
    state.likeLoading = false
  }
}

async function toggleFollow() {
  if (!state.article) return
  if (!user.isLogin) {
    ElMessage.warning('请先登录')
    return requireLoginThen(toggleFollow)
  }
  if (state.followLoading) return
  state.followLoading = true
  try {
    const { data } = await api.post('/follow/toggle', { targetUserId: state.article.authorId })
    if (data.code !== 0) throw new Error(data.message || '操作失败')
    state.following = !!data.data?.following
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '操作失败')
  } finally {
    state.followLoading = false
  }
}

function openAuthorProfile() {
  if (!state.article?.authorId) return
  router.push(`/user/${state.article.authorId}`)
}

onMounted(load)
watch(
  () => route.params.id,
  () => load(),
)

// Login/VIP status may change while staying on the detail page.
// If the article is VIP and viewer becomes VIP, reload to fetch full content.
watch(
  () => user.vipStatus,
  (v) => {
    if (v && state.article?.visible === 'vip') load()
  },
)
</script>

<template>
  <div class="page detail">
    <div v-if="state.loading" class="loading">加载中…</div>

    <div v-else-if="!state.article" class="empty">文章不存在或加载失败</div>

    <article v-else class="paper-card body rise-in">
      <header class="head">
        <div class="title-row">
          <h1 class="t">{{ state.article.title }}</h1>
          <span v-if="state.article.visible === 'vip'" class="vip">VIP</span>
          <span v-if="state.article.visible === 'vip' && Number(state.article.price) > 0" class="vip-price">¥{{ state.article.price }}</span>
        </div>
        <div class="meta">
          <div class="author clickable-author" @click="openAuthorProfile">
            <img v-if="authorImgOk" class="av" :src="state.article.authorAvatar" alt="" @error="authorImgOk=false" />
            <div v-else class="av fallback" aria-hidden="true">A</div>
            <span class="name">{{ state.article.authorName }}</span>
          </div>
          <div class="right">
            <span class="m">{{ publishedText }}</span>
            <span class="m">阅读 {{ state.article.readCount }}</span>
            <span class="m">点赞 {{ state.article.likeCount }}</span>
          </div>
        </div>

        <div class="actions">
          <el-button
            class="act"
            :loading="state.likeLoading"
            :type="state.liked ? 'primary' : 'default'"
            @click="toggleLike"
          >
            {{ state.liked ? '已点赞' : '点赞' }}（{{ state.article.likeCount }}）
          </el-button>
          <el-button class="act" :loading="state.followLoading" @click="toggleFollow">
            {{ state.following ? '已关注' : '关注作者' }}
          </el-button>
          <template v-if="isAuthorViewingOwnArticle">
            <el-button class="act own-edit" @click="goEditArticle">编辑文章</el-button>
            <el-button class="act own-delete" @click="askDeleteArticle">删除文章</el-button>
          </template>
        </div>
        <transition name="confirm-fade">
          <div v-if="state.showDeleteConfirm && isAuthorViewingOwnArticle" class="delete-confirm">
            <div class="delete-confirm-title">确认删除这篇文章？</div>
            <div class="delete-confirm-sub">删除后不可恢复。</div>
            <div class="delete-confirm-actions">
              <el-button size="small" @click="cancelDeleteArticle">取消</el-button>
              <el-button size="small" type="danger" :loading="state.deleteLoading" @click="confirmDeleteArticle">确认删除</el-button>
            </div>
          </div>
        </transition>
      </header>

      <section class="content">
        <div class="md-wrap">
          <div class="md" :class="{ preview: isVipLocked }" v-html="html" />
        </div>

        <div v-if="isVipLocked" class="vip-lock">
          <div class="lock-card">
            <div class="lock-head">
              <span class="badge">VIP ONLY</span>
              <span class="icon" aria-hidden="true">
                <el-icon><Lock /></el-icon>
              </span>
            </div>
            <div class="msg">后续内容已锁定</div>
            <div class="sub" v-if="!user.isLogin">登录后可查看是否已具备 VIP 权限。</div>
            <div class="sub" v-else>当前账号不是 VIP，可开通 VIP 或付费购买单篇。</div>
            <div class="sub price" v-if="Number(state.article.price) > 0">单篇解锁价：¥{{ state.article.price }}</div>

            <div class="btns">
              <el-button v-if="!user.isLogin" type="primary" @click="onClickUnlock">登录解锁</el-button>
              <template v-else>
                <el-button type="primary" @click="onClickUnlock">去开通 VIP</el-button>
                <el-button type="warning" @click="openPurchaseDialog">购买本篇</el-button>
              </template>
            </div>
          </div>
        </div>
      </section>
    </article>

    <el-dialog
      v-model="purchaseVisible"
      title="解锁本篇（模拟支付）"
      width="min(92vw, 460px)"
      class="article-purchase-dialog"
      append-to-body
      destroy-on-close
    >
      <div v-loading="purchaseLoading" class="purchase-box">
        <p v-if="purchaseTitleHint" class="purchase-article-name">{{ purchaseTitleHint }}</p>
        <div class="purchase-row">
          <span>本篇原价</span>
          <strong>¥{{ Number(purchaseBasePrice).toFixed(2) }}</strong>
        </div>
        <el-form-item label="选择优惠券（可选）">
          <el-select v-model="selectedPurchaseVoucherId" clearable placeholder="不使用优惠券" class="purchase-select">
            <el-option
              v-for="c in purchaseCoupons"
              :key="c.voucherId"
              :label="`${c.title} - 减¥${Number(c.discountAmount || 0).toFixed(2)}`"
              :value="c.voucherId"
            />
          </el-select>
        </el-form-item>
        <div class="purchase-row discount">
          <span>优惠抵扣</span>
          <strong>-¥{{ Number(purchaseDiscount).toFixed(2) }}</strong>
        </div>
        <div class="purchase-row final">
          <span>实付金额</span>
          <strong>¥{{ Number(purchasePayAmount).toFixed(2) }}</strong>
        </div>
        <p class="purchase-tip">请确认金额后点击「立即支付」，模拟支付成功后将解锁全文。</p>
      </div>
      <template #footer>
        <el-button @click="purchaseVisible = false">取消</el-button>
        <el-button type="primary" class="purchase-pay-btn" :loading="purchasePaying" :disabled="purchaseLoading" @click="confirmPayPurchase">
          立即支付
        </el-button>
      </template>
    </el-dialog>

    <LoginModal v-model="showLogin" :onSuccess="onLoginSuccess" />
  </div>
</template>

<style scoped lang="scss">
.detail {
  padding-bottom: 90px;
}

.loading,
.empty {
  padding: 24px 6px;
  text-align: center;
  font-family: var(--font-ui);
  letter-spacing: 1px;
  color: rgba(239, 231, 214, 0.65);
}

.body {
  padding: 18px;
}

.head {
  padding: 8px 8px 14px;
  border-bottom: 1px solid var(--line-2);
}

.title-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.t {
  margin: 0;
  font-family: var(--font-title);
  font-weight: 400;
  letter-spacing: 0.9px;
  font-size: clamp(28px, 4vw, 36px);
  line-height: 1.15;
}

.vip {
  margin-top: 6px;
  font-family: var(--font-ui);
  letter-spacing: 1.2px;
  font-size: 12px;
  padding: 6px 10px;
  border-radius: var(--radius-pill);
  border: 1px solid rgba(242, 196, 109, 0.35);
  background: rgba(242, 196, 109, 0.1);
  color: rgba(242, 196, 109, 0.95);
}

.vip-price {
  margin-top: 6px;
  font-family: var(--font-ui);
  letter-spacing: 1px;
  font-size: 12px;
  padding: 6px 10px;
  border-radius: var(--radius-pill);
  border: 1px solid rgba(240, 75, 58, 0.35);
  background: rgba(240, 75, 58, 0.12);
  color: rgba(240, 75, 58, 0.95);
}

.meta {
  margin-top: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.author {
  display: flex;
  align-items: center;
  gap: 10px;
}

.clickable-author {
  cursor: pointer;
}

.av {
  width: 34px;
  height: 34px;
  border-radius: 14px;
  border: 1px solid rgba(239, 231, 214, 0.14);
  object-fit: cover;
}

.av.fallback {
  display: grid;
  place-items: center;
  font-family: var(--font-ui);
  letter-spacing: 1px;
  color: rgba(239, 231, 214, 0.6);
  background: rgba(0, 0, 0, 0.18);
}

.name {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  color: rgba(239, 231, 214, 0.86);
}

.right {
  display: flex;
  gap: 10px;
  color: rgba(239, 231, 214, 0.6);
  font-family: var(--font-ui);
  letter-spacing: 0.6px;
  font-size: 12px;

  .m {
    padding: 4px 8px;
    border-radius: var(--radius-pill);
    border: 1px solid var(--line-3);
    background: rgba(239, 231, 214, 0.04);
  }
}

.actions {
  margin-top: 14px;
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.act {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
}

.own-edit {
  border-color: rgba(25, 179, 165, 0.35);
  color: rgba(223, 246, 242, 0.95);
  background: linear-gradient(180deg, rgba(25, 179, 165, 0.18), rgba(25, 179, 165, 0.08));
}

.own-delete {
  border-color: rgba(240, 75, 58, 0.35);
  color: rgba(255, 214, 210, 0.95);
  background: linear-gradient(180deg, rgba(240, 75, 58, 0.18), rgba(240, 75, 58, 0.08));
}

.delete-confirm {
  margin-top: 10px;
  width: min(320px, 100%);
  padding: 12px;
  border-radius: 14px;
  border: 1px solid rgba(25, 179, 165, 0.38);
  background:
    radial-gradient(420px 180px at 75% -10%, rgba(25, 179, 165, 0.16), transparent 68%),
    rgba(14, 26, 28, 0.95);
  box-shadow: 0 12px 26px rgba(0, 0, 0, 0.36);
}

.delete-confirm-title {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  color: rgba(223, 246, 242, 0.96);
  font-size: 14px;
}

.delete-confirm-sub {
  margin-top: 4px;
  color: rgba(223, 246, 242, 0.72);
  font-size: 12px;
}

.delete-confirm-actions {
  margin-top: 10px;
  display: flex;
  justify-content: flex-end;
  gap: 8px;

  :deep(.el-button) {
    font-family: var(--font-ui);
    letter-spacing: 0.6px;
  }
}

.confirm-fade-enter-active,
.confirm-fade-leave-active {
  transition: opacity 160ms ease, transform 160ms ease;
}

.confirm-fade-enter-from,
.confirm-fade-leave-to {
  opacity: 0;
  transform: translateY(6px);
}

.content {
  position: relative;
  padding: 18px 8px 8px;
}

.md-wrap {
  border: 1px solid var(--line-3);
  border-radius: var(--radius-lg);
  background: rgba(0, 0, 0, 0.2);
  padding: 12px 14px;
}

.md {
  line-height: 1.75;
  color: rgba(239, 231, 214, 0.86);
}

.md.preview {
  // A subtle hint that content continues below.
  mask-image: linear-gradient(180deg, rgba(0, 0, 0, 1) 72%, rgba(0, 0, 0, 0) 100%);
  -webkit-mask-image: linear-gradient(180deg, rgba(0, 0, 0, 1) 72%, rgba(0, 0, 0, 0) 100%);
}

.md :deep(h1),
.md :deep(h2),
.md :deep(h3) {
  font-family: var(--font-title);
  letter-spacing: 0.7px;
  font-weight: 400;
}

.md :deep(blockquote) {
  margin: 12px 0;
  padding: 10px 12px;
  border-left: 3px solid rgba(25, 179, 165, 0.6);
  background: rgba(25, 179, 165, 0.08);
  border-radius: 12px;
  color: rgba(239, 231, 214, 0.78);
}

.md :deep(pre) {
  background: rgba(0, 0, 0, 0.28);
  border: 1px solid rgba(239, 231, 214, 0.14);
  border-radius: 14px;
  padding: 12px;
  overflow: auto;
}

.md :deep(code) {
  font-family: var(--font-mono);
}


.vip-lock {
  margin-top: 16px;
}

.lock-card {
  width: min(600px, 100%);
  margin: 0 auto;
  padding: 16px;
  border-radius: var(--radius-xl);
  border: 1px solid rgba(242, 196, 109, 0.28);
  background:
    radial-gradient(700px 260px at 50% 10%, rgba(242, 196, 109, 0.12), transparent 70%),
    rgba(16, 18, 25, 0.82);
  box-shadow: var(--shadow-elevated);
  text-align: center;
}

.lock-head {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 6px 10px;
  border-radius: 999px;
  border: 1px solid rgba(242, 196, 109, 0.35);
  background: rgba(242, 196, 109, 0.1);
  color: rgba(242, 196, 109, 0.95);
  font-family: var(--font-ui);
  letter-spacing: 1.4px;
  font-size: 12px;
}

.icon {
  color: rgba(242, 196, 109, 0.95);
}

.msg {
  margin-top: 10px;
  font-family: var(--font-title);
  letter-spacing: 0.8px;
  font-size: 24px;
}

.sub {
  margin-top: 6px;
  color: rgba(239, 231, 214, 0.68);
  font-size: 13px;
}

.sub.price {
  color: rgba(242, 196, 109, 0.95);
  font-weight: 600;
}

.btns {
  margin-top: 12px;
  display: flex;
  justify-content: center;
  gap: 10px;
  flex-wrap: wrap;

  :deep(.el-button) {
    font-family: var(--font-ui);
    letter-spacing: 0.8px;
  }
}

.purchase-box {
  display: grid;
  gap: 10px;
}

.purchase-article-name {
  margin: 0;
  font-size: 13px;
  line-height: 1.45;
  color: rgba(239, 231, 214, 0.72);
  font-family: var(--font-body);
}

.purchase-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border: 1px solid rgba(239, 231, 214, 0.14);
  background: rgba(0, 0, 0, 0.16);
  border-radius: 12px;
  padding: 10px 12px;
  font-family: var(--font-ui);
  letter-spacing: 0.6px;
}

.purchase-row.discount strong {
  color: rgba(25, 179, 165, 0.95);
}

.purchase-row.final strong {
  color: rgba(242, 196, 109, 0.95);
  font-size: 18px;
}

.purchase-tip {
  margin: 0;
  color: rgba(239, 231, 214, 0.62);
  font-size: 12px;
  line-height: 1.5;
}

.purchase-select {
  width: 100%;
}

.purchase-pay-btn {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
}

.purchase-box :deep(.el-form-item) {
  margin-bottom: 0;
}

@media (max-width: 520px) {
  .t {
    font-size: 24px;
  }
}
</style>
