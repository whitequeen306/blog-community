<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import api, { shouldSilenceError } from '@/api'
import { useUserStore } from '@/stores/user'
import ArticleCard from '@/components/ArticleCard.vue'
import { uploadFileToServer } from '@/utils/fileUpload'

const MAX_IMAGE_BYTES = 10 * 1024 * 1024

/**
 * 个人页（需登录）
 * - 头部：头像、昵称、VIP 标识、简介
 * - 数据栏：获赞数、关注数、粉丝数
 * - 我的文章：/api/article/my 分页加载
 * - 退出登录：清除 Pinia + localStorage，跳转登录页
 */

const router = useRouter()
const route = useRoute()
const user = useUserStore()

const avatarOk = ref(true)

const editVisible = ref(false)
const editSaving = ref(false)
const avatarUploading = ref(false)
const editForm = reactive({
  nickname: '',
  avatar: '',
  intro: '',
})

const vipVisible = ref(false)
const vipLoading = ref(false)
const vipPaying = ref(false)
const pwdVisible = ref(false)
const pwdSaving = ref(false)
const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
})
const vipBasePrice = ref(888)
const vipCoupons = ref([])
const selectedVoucherId = ref(null)
const activeFeed = ref('published')
const relationVisible = ref(false)
const relationTab = ref('following')
const relationLoading = ref(false)
const relationState = reactive({
  following: [],
  fans: [],
})

const state = reactive({
  loadingInfo: false,
  loadingList: false,
  loadingPurchased: false,
  list: [],
  purchasedList: [],
  page: 1,
  purchasedPage: 1,
  size: 8,
  purchasedSize: 8,
  hasMore: true,
  purchasedHasMore: true,
  loaded: false,
  purchasedLoaded: false,
  listError: '',
  purchasedError: '',
})

const vipText = computed(() => (user.vipStatus ? 'VIP' : '普通用户'))
const vipDiscount = computed(() => {
  const selected = vipCoupons.value.find((c) => String(c.voucherId) === String(selectedVoucherId.value))
  return Number(selected?.discountAmount || 0)
})
const vipPayAmount = computed(() => Math.max(0, Number(vipBasePrice.value || 0) - vipDiscount.value))

async function loadInfo() {
  state.loadingInfo = true
  try {
    avatarOk.value = true
    const { data } = await api.get('/user/info')
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    user.patchUser(data.data?.user)
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载失败')
  } finally {
    state.loadingInfo = false
  }
}

async function loadMy({ reset = false } = {}) {
  if (state.loadingList) return
  if (!state.hasMore && !reset) return
  state.loadingList = true
  state.listError = ''
  try {
    const page = reset ? 1 : state.page
    const { data } = await api.get('/article/my', { params: { page, size: state.size } })
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    const res = data.data
    const next = res.list || []
    state.list = reset ? next : [...state.list, ...next]
    state.page = (res.page || page) + 1
    state.hasMore = !!res.hasMore
  } catch (e) {
    if (shouldSilenceError(e)) return
    state.listError = e?.message || '加载失败'
    ElMessage.error(state.listError)
    if (reset) state.hasMore = false
  } finally {
    state.loaded = true
    state.loadingList = false
  }
}

async function loadPurchased({ reset = false } = {}) {
  if (state.loadingPurchased) return
  if (!state.purchasedHasMore && !reset) return
  state.loadingPurchased = true
  state.purchasedError = ''
  try {
    const page = reset ? 1 : state.purchasedPage
    const { data } = await api.get('/article/purchased', { params: { page, size: state.purchasedSize } })
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    const res = data.data
    const next = res.list || []
    state.purchasedList = reset ? next : [...state.purchasedList, ...next]
    state.purchasedPage = (res.page || page) + 1
    state.purchasedHasMore = !!res.hasMore
  } catch (e) {
    if (shouldSilenceError(e)) return
    state.purchasedError = e?.message || '加载失败'
    ElMessage.error(state.purchasedError)
    if (reset) state.purchasedHasMore = false
  } finally {
    state.purchasedLoaded = true
    state.loadingPurchased = false
  }
}

function formatPurchasedTime(ts) {
  const t = Number(ts || 0)
  if (!t) return '--'
  const d = new Date(t)
  const yyyy = d.getFullYear()
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const dd = String(d.getDate()).padStart(2, '0')
  const hh = String(d.getHours()).padStart(2, '0')
  const mi = String(d.getMinutes()).padStart(2, '0')
  return `${yyyy}-${mm}-${dd} ${hh}:${mi}`
}

function onScroll(e) {
  const el = e.target
  if (!el) return
  const nearBottom = el.scrollTop + el.clientHeight >= el.scrollHeight - 120
  if (nearBottom) {
    if (activeFeed.value === 'published') {
      loadMy()
    } else {
      loadPurchased()
    }
  }
}

function logout() {
  user.logout()
  router.replace('/login')
}

function openRelationDialog(type) {
  relationTab.value = type
  relationVisible.value = true
  loadRelation(type)
}

async function loadRelation(type) {
  if (!user.userId) return
  relationLoading.value = true
  try {
    const { data } = await api.get(`/user/${user.userId}/${type}`, { params: { page: 1, size: 50 } })
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    relationState[type] = data.data?.list || []
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载失败')
  } finally {
    relationLoading.value = false
  }
}

function switchRelationTab(type) {
  relationTab.value = type
  if (!relationState[type]?.length) loadRelation(type)
}

function openUserProfile(uid) {
  if (!uid) return
  relationVisible.value = false
  router.push(`/user/${uid}`)
}

function beforeAvatarImageUpload(raw) {
  const okType = /^image\//.test(raw?.type || '') || /\.(jpe?g|png|webp|gif)$/i.test(raw?.name || '')
  if (!okType) {
    ElMessage.warning('请上传图片文件')
    return false
  }
  if (raw.size > MAX_IMAGE_BYTES) {
    ElMessage.warning('图片不能超过 10MB')
    return false
  }
  return true
}

async function handleAvatarUpload({ file }) {
  avatarUploading.value = true
  try {
    editForm.avatar = await uploadFileToServer(file, 'user-avatar')
    ElMessage.success('头像已上传')
  } catch (e) {
    if (!shouldSilenceError(e)) ElMessage.error(e?.message || '上传失败')
  } finally {
    avatarUploading.value = false
  }
}

function openEditProfile() {
  editForm.nickname = user.nickname || ''
  editForm.avatar = user.avatar || ''
  editForm.intro = user.intro || ''
  editVisible.value = true
}

function openPasswordDialog() {
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
  pwdVisible.value = true
}

async function changePassword() {
  if (!/^.{6,32}$/.test(pwdForm.oldPassword || '')) {
    ElMessage.warning('请输入 6-32 位旧密码')
    return
  }
  if (!/^.{6,32}$/.test(pwdForm.newPassword || '')) {
    ElMessage.warning('请输入 6-32 位新密码')
    return
  }
  if (pwdForm.oldPassword === pwdForm.newPassword) {
    ElMessage.warning('新密码不能与旧密码相同')
    return
  }
  pwdSaving.value = true
  try {
    const { data } = await api.post('/user/password/change', {
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword,
    })
    if (data.code !== 0) throw new Error(data.message || '修改失败')
    ElMessage.success(data.data || '密码修改成功')
    pwdVisible.value = false
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '修改失败')
  } finally {
    pwdSaving.value = false
  }
}

async function openVipDialog() {
  vipVisible.value = true
  vipLoading.value = true
  selectedVoucherId.value = null
  try {
    const { data } = await api.get('/user/vip/options')
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    vipBasePrice.value = Number(data.data?.basePrice || 888)
    vipCoupons.value = data.data?.coupons || []
  } catch (e) {
    vipVisible.value = false
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载失败')
  } finally {
    vipLoading.value = false
  }
}

async function saveProfile() {
  const nick = (editForm.nickname || '').trim()
  if (!nick) {
    ElMessage.warning('请填写昵称')
    return
  }
  editSaving.value = true
  try {
    const { data } = await api.put('/user/info', {
      nickname: nick,
      avatar: (editForm.avatar || '').trim(),
      intro: (editForm.intro || '').trim(),
    })
    if (data.code !== 0) throw new Error(data.message || '保存失败')
    user.patchUser(data.data?.user)
    ElMessage.success('已保存')
    editVisible.value = false
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '保存失败')
  } finally {
    editSaving.value = false
  }
}

async function payAndUpgradeVip() {
  if (user.vipStatus) {
    ElMessage.success('你已经是VIP了')
    vipVisible.value = false
    return
  }
  vipPaying.value = true
  try {
    const { data } = await api.post('/user/vip/upgrade', {
      voucherId: selectedVoucherId.value || null,
    })
    if (data.code !== 0) throw new Error(data.message || '支付失败')
    user.patchUser(data.data?.user)
    ElMessage.success(`支付成功，已成为VIP（实付 ¥${Number(data.data?.paidAmount || 0).toFixed(2)}）`)
    vipVisible.value = false
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '支付失败')
  } finally {
    vipPaying.value = false
  }
}

onMounted(async () => {
  await loadInfo()
  await Promise.all([
    loadMy({ reset: true }),
    loadPurchased({ reset: true }),
  ])
  if (route.query.openChangePassword === '1') {
    openPasswordDialog()
    router.replace({ path: '/profile' })
  }
})
</script>

<template>
  <div class="page profile" @scroll.passive="onScroll">
    <header class="paper-card head rise-in">
      <div class="top">
        <div class="av">
          <img v-if="user.avatar && avatarOk" :src="user.avatar" alt="" @error="avatarOk=false" />
          <div v-else class="fallback">U</div>
        </div>

        <div class="who">
          <div class="name-row">
            <div class="name">{{ user.nickname || '未命名用户' }}</div>
            <span class="vip" :class="{ on: user.vipStatus }">{{ vipText }}</span>
          </div>
          <div class="intro">{{ user.intro || '一句简短的自我介绍，像页脚的小字。' }}</div>
        </div>
      </div>

      <div class="stats">
        <div class="s">
          <div class="n">{{ user.likeCount }}</div>
          <div class="k">获赞</div>
        </div>
        <button type="button" class="s clickable" @click="openRelationDialog('following')">
          <div class="n">{{ user.followCount }}</div>
          <div class="k">关注</div>
        </button>
        <button type="button" class="s clickable" @click="openRelationDialog('fans')">
          <div class="n">{{ user.fansCount }}</div>
          <div class="k">粉丝</div>
        </button>
      </div>

      <div class="actions">
        <el-button v-if="!user.vipStatus" class="vip-upgrade-btn" @click="openVipDialog">成为VIP</el-button>
        <el-button class="edit-btn" @click="openEditProfile">编辑资料</el-button>
        <el-button class="pwd-btn" @click="openPasswordDialog">修改密码</el-button>
        <el-button class="logout" @click="logout">退出登录</el-button>
      </div>
      <div class="meta-row">
        <span>{{ user.vipStatus ? '会员有效' : '未开通会员' }}</span>
      </div>
    </header>

    <el-dialog
      v-model="relationVisible"
      title="关系列表"
      width="min(92vw, 520px)"
      append-to-body
      destroy-on-close
    >
      <div class="relation-tabs">
        <button type="button" class="feed-tab" :class="{ on: relationTab === 'following' }" @click="switchRelationTab('following')">关注</button>
        <button type="button" class="feed-tab" :class="{ on: relationTab === 'fans' }" @click="switchRelationTab('fans')">粉丝</button>
      </div>
      <div v-loading="relationLoading" class="relation-list">
        <button
          v-for="u in relationState[relationTab]"
          :key="`${relationTab}-${u.userId}`"
          type="button"
          class="relation-item"
          @click="openUserProfile(u.userId)"
        >
          <img class="relation-avatar" :src="u.avatar" alt="" />
          <div class="relation-meta">
            <div class="relation-name">{{ u.nickname }}</div>
            <div class="relation-intro">{{ u.intro || '这个人很神秘。' }}</div>
          </div>
          <span v-if="u.vipStatus" class="vip-mini">VIP</span>
        </button>
        <div v-if="!relationLoading && !(relationState[relationTab] || []).length" class="relation-empty">暂无数据</div>
      </div>
    </el-dialog>

    <el-dialog
      v-model="editVisible"
      title="编辑资料"
      width="min(92vw, 420px)"
      class="profile-edit-dialog"
      append-to-body
      destroy-on-close
    >
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="昵称（最多 20 字）">
          <el-input v-model="editForm.nickname" maxlength="20" show-word-limit placeholder="显示名称" />
        </el-form-item>
        <el-form-item label="头像">
          <div class="avatar-edit-row">
            <div v-if="editForm.avatar" class="avatar-edit-preview">
              <img :src="editForm.avatar" alt="头像预览" />
            </div>
            <div class="avatar-edit-actions">
              <el-upload
                :show-file-list="false"
                accept="image/jpeg,image/png,image/webp,image/gif"
                :before-upload="beforeAvatarImageUpload"
                :http-request="handleAvatarUpload"
              >
                <el-button :loading="avatarUploading">上传头像</el-button>
              </el-upload>
              <el-button v-if="editForm.avatar" text type="danger" size="small" @click="editForm.avatar = ''">
                移除
              </el-button>
            </div>
            <div class="avatar-edit-hint">保存到 MinIO；JPG/PNG/WebP/GIF，最大 10MB</div>
          </div>
        </el-form-item>
        <el-form-item label="简介（最多 80 字）">
          <el-input v-model="editForm.intro" type="textarea" :rows="3" maxlength="80" show-word-limit placeholder="一句话介绍自己" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" @click="saveProfile">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="vipVisible"
      title="成为VIP"
      width="min(92vw, 460px)"
      class="profile-vip-dialog"
      append-to-body
      destroy-on-close
    >
      <div v-loading="vipLoading" class="vip-box">
        <div class="vip-row">
          <span>VIP原价</span>
          <strong>¥{{ Number(vipBasePrice).toFixed(2) }}</strong>
        </div>
        <el-form-item label="选择优惠券（可选）">
          <el-select v-model="selectedVoucherId" clearable placeholder="不使用优惠券">
            <el-option v-for="c in vipCoupons" :key="c.voucherId" :label="`${c.title} - 减¥${Number(c.discountAmount || 0).toFixed(2)}`" :value="c.voucherId" />
          </el-select>
        </el-form-item>
        <div class="vip-row discount">
          <span>优惠抵扣</span>
          <strong>-¥{{ Number(vipDiscount).toFixed(2) }}</strong>
        </div>
        <div class="vip-row final">
          <span>实付金额</span>
          <strong>¥{{ Number(vipPayAmount).toFixed(2) }}</strong>
        </div>
        <p class="vip-tip">点击“立即支付”即视为支付成功并开通 VIP。</p>
      </div>
      <template #footer>
        <el-button @click="vipVisible = false">取消</el-button>
        <el-button class="vip-pay-btn" type="primary" :loading="vipPaying" @click="payAndUpgradeVip">立即支付</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="pwdVisible"
      title="修改密码"
      width="min(92vw, 420px)"
      class="profile-pwd-dialog"
      append-to-body
      destroy-on-close
    >
      <el-form label-position="top">
        <el-form-item label="旧密码">
          <el-input v-model="pwdForm.oldPassword" type="password" show-password maxlength="32" placeholder="请输入旧密码" />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="pwdForm.newPassword" type="password" show-password maxlength="32" placeholder="请输入新密码（6-32位）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdSaving" @click="changePassword">确认修改</el-button>
      </template>
    </el-dialog>

    <section class="section">
      <div class="feed-tabs paper-card">
        <button
          type="button"
          class="feed-tab"
          :class="{ on: activeFeed === 'published' }"
          @click="activeFeed = 'published'"
        >
          我发布的文章
        </button>
        <button
          type="button"
          class="feed-tab"
          :class="{ on: activeFeed === 'purchased' }"
          @click="activeFeed = 'purchased'"
        >
          我已购买的文章
        </button>
      </div>
    </section>

    <section v-if="activeFeed === 'published'" class="section">
      <div class="sec-head">
        <div class="h">我的文章</div>
        <div class="cap">MY POSTS</div>
      </div>
      <div v-if="state.list.length" class="list">
        <ArticleCard v-for="a in state.list" :key="a.id" :article="a" :twoColumn="false" />
      </div>
      <div v-else-if="state.loaded && !state.loadingList" class="empty paper-card rise-in">
        <h3>你还没有发布文章</h3>
        <p v-if="state.listError">{{ state.listError }}</p>
        <p v-else>去发布页写第一篇内容吧。</p>
      </div>

      <div class="foot">
        <span v-if="state.loadingList">加载中…</span>
        <span v-else-if="state.listError">加载失败，请稍后重试</span>
        <span v-else-if="!state.hasMore && state.list.length">已展示全部文章</span>
        <span v-else>下拉继续加载</span>
      </div>
    </section>

    <section v-else class="section">
      <div class="sec-head">
        <div class="h">我已购买的文章</div>
        <div class="cap">PURCHASED</div>
      </div>
      <div v-if="state.purchasedList.length" class="list">
        <div v-for="a in state.purchasedList" :key="`p-${a.id}-${a.purchasedAt || 0}`" class="purchased-item">
          <div class="purchase-meta">
            <span>实付 ¥{{ Number(a.paidAmount || 0).toFixed(2) }}</span>
            <span>购买于 {{ formatPurchasedTime(a.purchasedAt) }}</span>
          </div>
          <ArticleCard :article="a" :twoColumn="false" />
        </div>
      </div>
      <div v-else-if="state.purchasedLoaded && !state.loadingPurchased" class="empty paper-card rise-in">
        <h3>还没有已购文章</h3>
        <p v-if="state.purchasedError">{{ state.purchasedError }}</p>
        <p v-else>购买过 VIP 单篇后，会在这里展示记录。</p>
      </div>

      <div class="foot">
        <span v-if="state.loadingPurchased">加载中…</span>
        <span v-else-if="state.purchasedError">加载失败，请稍后重试</span>
        <span v-else-if="!state.purchasedHasMore && state.purchasedList.length">已展示全部已购文章</span>
        <span v-else>下拉继续加载</span>
      </div>
    </section>
  </div>
</template>

<style scoped lang="scss">
.profile {
  height: 100svh;
  overflow: auto;
  padding-bottom: 100px;
}

.head {
  padding: 16px;
  margin-top: 8px;
}

.top {
  display: grid;
  grid-template-columns: 78px 1fr;
  gap: 14px;
  align-items: center;
}

.av {
  width: 78px;
  height: 78px;
  border-radius: 26px;
  overflow: hidden;
  border: 1px solid rgba(239, 231, 214, 0.18);
  background: rgba(0, 0, 0, 0.18);

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }
  .fallback {
    width: 100%;
    height: 100%;
    display: grid;
    place-items: center;
    font-family: var(--font-ui);
    letter-spacing: 1px;
    color: rgba(239, 231, 214, 0.6);
  }
}

.name-row {
  display: flex;
  gap: 10px;
  align-items: baseline;
}

.name {
  font-family: var(--font-title);
  letter-spacing: 0.8px;
  font-size: 26px;
}

.vip {
  font-family: var(--font-ui);
  letter-spacing: 1.2px;
  font-size: 12px;
  padding: 6px 10px;
  border-radius: 999px;
  border: 1px solid rgba(239, 231, 214, 0.18);
  background: rgba(239, 231, 214, 0.06);
  color: rgba(239, 231, 214, 0.75);
}

.vip.on {
  border-color: rgba(242, 196, 109, 0.35);
  background: rgba(242, 196, 109, 0.1);
  color: rgba(242, 196, 109, 0.95);
}

.intro {
  margin-top: 4px;
  color: rgba(239, 231, 214, 0.66);
  font-size: 13px;
}

.stats {
  margin-top: 14px;
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.s {
  border: 1px solid rgba(239, 231, 214, 0.12);
  border-radius: 16px;
  padding: 10px 10px;
  background: rgba(0, 0, 0, 0.16);
  text-align: center;
}

.s.clickable {
  cursor: pointer;
}

.n {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  font-size: 20px;
  color: rgba(239, 231, 214, 0.9);
}

.k {
  margin-top: 2px;
  font-family: var(--font-ui);
  letter-spacing: 1.4px;
  font-size: 12px;
  color: rgba(239, 231, 214, 0.6);
}

.actions {
  margin-top: 12px;
  display: flex;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 10px;
}

.meta-row {
  margin-top: 12px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;

  span {
    font-family: var(--font-ui);
    letter-spacing: 0.8px;
    font-size: 12px;
    padding: 4px 10px;
    border-radius: var(--radius-pill);
    border: 1px solid var(--line);
    background: rgba(239, 231, 214, 0.05);
    color: var(--text-dim);
  }
}

.logout {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
}

.edit-btn {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  border-radius: 12px;
  border: 1px solid rgba(25, 179, 165, 0.34);
  background: linear-gradient(180deg, rgba(25, 179, 165, 0.2), rgba(25, 179, 165, 0.1));
  color: rgba(223, 246, 242, 0.95);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.06);
  transition: transform 180ms ease, border-color 180ms ease, background 180ms ease;
}

.vip-upgrade-btn {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  border-radius: 12px;
  border: 1px solid rgba(242, 196, 109, 0.4);
  background: linear-gradient(180deg, rgba(242, 196, 109, 0.24), rgba(242, 196, 109, 0.12));
  color: rgba(255, 234, 184, 0.98);
}

.pwd-btn {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  border-radius: 12px;
  border: 1px solid rgba(242, 196, 109, 0.4);
  background: linear-gradient(180deg, rgba(242, 196, 109, 0.2), rgba(242, 196, 109, 0.09));
  color: rgba(255, 236, 193, 0.96);
}

.pwd-btn:hover {
  border-color: rgba(242, 196, 109, 0.58);
  background: linear-gradient(180deg, rgba(242, 196, 109, 0.3), rgba(242, 196, 109, 0.14));
}

.vip-upgrade-btn:hover {
  border-color: rgba(242, 196, 109, 0.58);
  background: linear-gradient(180deg, rgba(242, 196, 109, 0.34), rgba(242, 196, 109, 0.17));
}

.vip-box {
  display: grid;
  gap: 10px;
}

.vip-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border: 1px solid rgba(239, 231, 214, 0.14);
  background: rgba(0, 0, 0, 0.16);
  border-radius: 12px;
  padding: 10px 12px;
}

.vip-row.discount strong {
  color: rgba(25, 179, 165, 0.95);
}

.vip-row.final strong {
  color: rgba(242, 196, 109, 0.95);
  font-size: 18px;
}

.vip-tip {
  margin: 0;
  color: rgba(239, 231, 214, 0.62);
  font-size: 12px;
}

.vip-pay-btn {
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
}

.edit-btn:hover {
  transform: translateY(-1px);
  border-color: rgba(25, 179, 165, 0.5);
  background: linear-gradient(180deg, rgba(25, 179, 165, 0.28), rgba(25, 179, 165, 0.14));
  color: rgba(235, 251, 248, 0.98);
}

.section {
  margin-top: 12px;
}

.feed-tabs {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  padding: 8px;
}

.feed-tab {
  border: 1px solid var(--line);
  background: rgba(16, 18, 25, 0.6);
  color: var(--text-dim);
  border-radius: var(--radius-md);
  padding: 10px 12px;
  cursor: pointer;
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  transition: all var(--motion-fast) var(--motion-ease);
}

.feed-tab:hover {
  transform: translateY(-1px);
  border-color: rgba(25, 179, 165, 0.35);
}

.feed-tab.on {
  color: var(--text);
  border-color: rgba(25, 179, 165, 0.45);
  background: rgba(25, 179, 165, 0.14);
  box-shadow: inset 0 0 0 1px rgba(25, 179, 165, 0.2);
}

.relation-tabs {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  margin-bottom: 10px;
}

.relation-list {
  min-height: 120px;
  display: grid;
  gap: 8px;
}

.relation-item {
  border: 1px solid var(--line);
  background: rgba(16, 18, 25, 0.7);
  border-radius: var(--radius-md);
  padding: 8px 10px;
  display: grid;
  grid-template-columns: 42px 1fr auto;
  align-items: center;
  gap: 10px;
  text-align: left;
  cursor: pointer;
}

.relation-avatar {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  object-fit: cover;
}

.relation-name {
  font-family: var(--font-title);
}

.relation-intro {
  margin-top: 2px;
  color: var(--text-dim);
  font-size: 12px;
}

.vip-mini {
  padding: 4px 8px;
  border-radius: 999px;
  border: 1px solid rgba(242, 196, 109, 0.35);
  background: rgba(242, 196, 109, 0.1);
  color: rgba(242, 196, 109, 0.95);
  font-size: 12px;
}

.relation-empty {
  text-align: center;
  color: var(--text-dim);
  padding: 16px 0;
}

.sec-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding: 6px 4px 10px;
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
  gap: 12px;
}

.purchased-item {
  display: grid;
  gap: 8px;
}

.purchase-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 8px 10px;
  border-radius: var(--radius-md);
  border: 1px solid var(--line);
  background: rgba(239, 231, 214, 0.05);
  color: var(--text-dim);
  font-family: var(--font-ui);
  letter-spacing: 0.6px;
  font-size: 12px;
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

.foot {
  padding: 14px 0 6px;
  text-align: center;
  color: rgba(239, 231, 214, 0.6);
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
}

.avatar-edit-row {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.avatar-edit-preview img {
  width: 72px;
  height: 72px;
  border-radius: 16px;
  object-fit: cover;
  border: 1px solid var(--line);
}

.avatar-edit-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.avatar-edit-hint {
  font-size: 12px;
  color: rgba(239, 231, 214, 0.58);
  line-height: 1.45;
}

@media (max-width: 520px) {
  .top {
    grid-template-columns: 68px 1fr;
  }
  .av {
    width: 68px;
    height: 68px;
    border-radius: 24px;
  }
}
</style>
