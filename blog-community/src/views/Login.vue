<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import api from '@/api'
import { useUserStore } from '@/stores/user'

/**
 * 登录页（独立页面，不嵌套底部导航）
 * 表单：手机号（11位）、验证码/密码 双模式
 * 获取验证码：倒计时 60 秒，调用 /api/user/code
 * 登录：调用 /api/user/login，成功后跳转 redirect 或首页
 */

const route = useRoute()
const router = useRouter()
const user = useUserStore()

const form = reactive({
  phone: '',
  code: '',
  password: '',
})
const loginMode = ref('password')
const forgotVisible = ref(false)
const forgotLoading = ref(false)
const forgotCooldown = ref(0)
const forgotForm = reactive({
  phone: '',
  code: '',
})
let forgotTimer = null

const loadingCode = ref(false)
const loadingLogin = ref(false)
const cooldown = ref(0)
let timer = null

/** 与暗房主题一致的 MessageBox（挂载在 body，需非 scoped 样式） */
const MSGBOX_CLASS = 'darkroom-msgbox'
const MSGBOX_OPTS = {
  confirmButtonText: '确定',
  customClass: MSGBOX_CLASS,
  dangerouslyUseHTMLString: true,
  showClose: false,
}
const NEW_USER_MSGBOX_OPTS = {
  ...MSGBOX_OPTS,
  confirmButtonText: '修改密码',
  cancelButtonText: '稍后再说',
  showCancelButton: true,
  distinguishCancelAndClose: true,
}

const HTML_NEW_USER_ALERT = `
<div class="darkroom-msgbox-body">
  <p>你的账号已首次开通。<span class="darkroom-msgbox-em">初始登录密码</span>为 <span class="darkroom-msgbox-code">123456</span>（与「<span class="darkroom-msgbox-em">忘记密码</span>」重置后的密码一致）。为保障账号安全，请尽快前往「<span class="darkroom-msgbox-em">个人中心 → 修改密码</span>」更换密码。</p>
</div>
`

const HTML_RESET_PWD_ALERT = `
<div class="darkroom-msgbox-body">
  <p>你的<span class="darkroom-msgbox-em">登录密码</span>已重置为 <span class="darkroom-msgbox-code">123456</span>。请使用该密码登录，并尽快前往「<span class="darkroom-msgbox-em">个人中心 → 修改密码</span>」更换为自有密码。</p>
</div>
`

function stopTimer() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

function stopForgotTimer() {
  if (forgotTimer) {
    clearInterval(forgotTimer)
    forgotTimer = null
  }
}

function startCooldown() {
  cooldown.value = 60
  stopTimer()
  timer = setInterval(() => {
    cooldown.value = Math.max(0, cooldown.value - 1)
    if (!cooldown.value) stopTimer()
  }, 1000)
}

function startForgotCooldown() {
  forgotCooldown.value = 60
  stopForgotTimer()
  forgotTimer = setInterval(() => {
    forgotCooldown.value = Math.max(0, forgotCooldown.value - 1)
    if (!forgotCooldown.value) stopForgotTimer()
  }, 1000)
}

async function getCode() {
  if (cooldown.value) return
  if (!/^1[3-9]\d{9}$/.test(form.phone)) {
    ElMessage.error('请输入正确的中国大陆手机号')
    return
  }
  loadingCode.value = true
  try {
    const { data } = await api.post('/user/code', { phone: form.phone })
    if (data.code !== 0) throw new Error(data.message || '获取验证码失败')
    ElMessage.success('验证码已发送，请注意查收')
    startCooldown()
  } catch (e) {
    ElMessage.error(e?.message || '获取验证码失败')
  } finally {
    loadingCode.value = false
  }
}

async function login() {
  if (!/^1[3-9]\d{9}$/.test(form.phone)) {
    ElMessage.error('请输入正确的中国大陆手机号')
    return
  }
  if (loginMode.value === 'code') {
    if (!/^\d{6}$/.test(form.code)) {
      ElMessage.error('请输入 6 位验证码')
      return
    }
  } else {
    if (!/^.{6,32}$/.test(form.password || '')) {
      ElMessage.error('请输入 6-32 位密码')
      return
    }
  }

  loadingLogin.value = true
  try {
    const payload =
      loginMode.value === 'code'
        ? { phone: form.phone, code: form.code }
        : { phone: form.phone, password: form.password }
    const { data } = await api.post('/user/login', payload)
    if (data.code !== 0) throw new Error(data.message || '登录失败')
    user.setLogin({ token: data.data.token, user: data.data.user })
    ElMessage.success('登录成功')

    let goChangePasswordNow = false
    if (data.data?.newlyRegistered) {
      try {
        await ElMessageBox.confirm(HTML_NEW_USER_ALERT, '安全提示', NEW_USER_MSGBOX_OPTS)
        goChangePasswordNow = true
      } catch {
        ElMessage.info('你可以稍后在个人主页点击「修改密码」完成设置')
      }
    }

    if (goChangePasswordNow) {
      router.replace({ path: '/profile', query: { openChangePassword: '1' } })
    } else {
      const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
      router.replace(redirect)
    }
  } catch (e) {
    ElMessage.error(e?.message || '登录失败')
  } finally {
    loadingLogin.value = false
  }
}

function openForgot() {
  forgotForm.phone = form.phone || ''
  forgotForm.code = ''
  forgotVisible.value = true
}

async function getForgotCode() {
  if (forgotCooldown.value) return
  if (!/^1[3-9]\d{9}$/.test(forgotForm.phone)) {
    ElMessage.error('请输入正确的中国大陆手机号')
    return
  }
  forgotLoading.value = true
  try {
    const { data } = await api.post('/user/code', { phone: forgotForm.phone })
    if (data.code !== 0) throw new Error(data.message || '获取验证码失败')
    ElMessage.success('验证码已发送，请注意查收')
    startForgotCooldown()
  } catch (e) {
    ElMessage.error(e?.message || '获取验证码失败')
  } finally {
    forgotLoading.value = false
  }
}

async function resetPassword() {
  if (!/^1[3-9]\d{9}$/.test(forgotForm.phone)) {
    ElMessage.error('请输入正确的中国大陆手机号')
    return
  }
  if (!/^\d{6}$/.test(forgotForm.code)) {
    ElMessage.error('请输入 6 位验证码')
    return
  }
  forgotLoading.value = true
  try {
    const { data } = await api.post('/user/password/forgot', {
      phone: forgotForm.phone,
      code: forgotForm.code,
    })
    if (data.code !== 0) throw new Error(data.message || '重置失败')
    forgotVisible.value = false
    await ElMessageBox.alert(HTML_RESET_PWD_ALERT, '密码已重置', MSGBOX_OPTS)
  } catch (e) {
    ElMessage.error(e?.message || '重置失败')
  } finally {
    forgotLoading.value = false
  }
}
</script>

<template>
  <div class="login">
    <div class="panel paper-card rise-in">
      <div class="brand">
        <div class="stamp">DARKROOM</div>
        <h1 class="title">暗房社区</h1>
        <p class="sub">登录后可点赞、关注作者、发布文章、参与 VIP 秒杀。</p>
        <div class="quick">
          <span>手机号验证码 / 密码登录</span>
          <span>登录后自动跳转原页面</span>
        </div>
      </div>

      <el-form label-position="top" class="form">
        <el-form-item label="手机号">
          <el-input v-model="form.phone" maxlength="11" placeholder="11 位手机号" />
        </el-form-item>

        <el-form-item label="登录方式">
          <el-radio-group v-model="loginMode" class="mode-switch">
            <el-radio-button label="password">密码登录</el-radio-button>
            <el-radio-button label="code">验证码登录</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <el-form-item v-if="loginMode === 'code'" label="验证码">
          <div class="code-row">
            <el-input v-model="form.code" maxlength="6" placeholder="6 位验证码" />
            <el-button :loading="loadingCode" :disabled="!!cooldown" @click="getCode">
              {{ cooldown ? `${cooldown} 秒后重试` : '获取验证码' }}
            </el-button>
          </div>
        </el-form-item>

        <el-form-item v-else label="密码">
          <el-input v-model="form.password" type="password" show-password maxlength="32" placeholder="6-32 位密码" />
        </el-form-item>

        <el-button class="btn" type="primary" :loading="loadingLogin" @click="login">登录</el-button>
        <button type="button" class="forgot-link" @click="openForgot">忘记密码？</button>
        <div class="tip">未注册手机号请使用「验证码登录」完成首次开通；已注册用户可使用密码登录。</div>
      </el-form>
    </div>
    <el-dialog
      v-model="forgotVisible"
      title="忘记密码"
      width="min(92vw, 420px)"
      append-to-body
      destroy-on-close
    >
      <el-form label-position="top">
        <el-form-item label="手机号">
          <el-input v-model="forgotForm.phone" maxlength="11" placeholder="11 位手机号" />
        </el-form-item>
        <el-form-item label="验证码">
          <div class="code-row">
            <el-input v-model="forgotForm.code" maxlength="6" placeholder="6 位验证码" />
            <el-button :loading="forgotLoading" :disabled="!!forgotCooldown" @click="getForgotCode">
              {{ forgotCooldown ? `${forgotCooldown} 秒后重试` : '获取验证码' }}
            </el-button>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="forgotVisible = false">取消</el-button>
        <el-button type="primary" :loading="forgotLoading" @click="resetPassword">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped lang="scss">
.login {
  min-height: 100svh;
  display: grid;
  place-items: center;
  padding: 24px 16px;
}

.panel {
  width: min(460px, 100%);
  padding: 20px;
}

.brand {
  padding: 10px 10px 2px;
}

.stamp {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 30px;
  padding: 0 12px;
  border-radius: var(--radius-pill);
  border: 1px solid rgba(242, 196, 109, 0.4);
  color: rgba(242, 196, 109, 0.95);
  font-family: var(--font-ui);
  letter-spacing: 1.4px;
  background: rgba(242, 196, 109, 0.08);
}

.quick {
  margin-top: 10px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;

  span {
    font-family: var(--font-ui);
    font-size: 12px;
    letter-spacing: 0.7px;
    padding: 4px 10px;
    border-radius: var(--radius-pill);
    border: 1px solid var(--line);
    color: var(--text-dim);
    background: rgba(239, 231, 214, 0.05);
  }
}

.title {
  font-family: var(--font-title);
  font-weight: 400;
  letter-spacing: 0.8px;
  margin: 12px 0 6px;
  font-size: 34px;
}

.sub {
  margin: 0 0 10px;
  color: rgba(239, 231, 214, 0.68);
  line-height: 1.5;
}

.form {
  padding: 10px;
}

.code-row {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 10px;
}

.mode-switch {
  width: 100%;

  :deep(.el-radio-button) {
    width: 50%;
  }
  :deep(.el-radio-button__inner) {
    width: 100%;
    background: rgba(239, 231, 214, 0.05);
    border-color: var(--line);
    color: var(--text-dim);
    box-shadow: none;
    letter-spacing: 0.6px;
  }
  :deep(.el-radio-button:first-child .el-radio-button__inner) {
    border-top-left-radius: var(--radius-pill);
    border-bottom-left-radius: var(--radius-pill);
  }
  :deep(.el-radio-button:last-child .el-radio-button__inner) {
    border-top-right-radius: var(--radius-pill);
    border-bottom-right-radius: var(--radius-pill);
  }
  :deep(.el-radio-button__original-radio:checked + .el-radio-button__inner) {
    background: linear-gradient(135deg, rgba(242, 196, 109, 0.2), rgba(242, 196, 109, 0.08));
    border-color: rgba(242, 196, 109, 0.55);
    color: var(--text-main);
  }
}

.btn {
  width: 100%;
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  margin-top: 4px;
}

.forgot-link {
  margin-top: 10px;
  border: 0;
  background: transparent;
  color: rgba(242, 196, 109, 0.9);
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  cursor: pointer;
  width: 100%;
  text-align: right;
}

.tip {
  margin-top: 12px;
  text-align: center;
  color: rgba(239, 231, 214, 0.62);
  font-size: 12px;
}
</style>

<style lang="scss">
/* ElMessageBox 挂在 body 上，不用 scoped */
.el-overlay.is-message-box {
  background-color: rgba(8, 10, 14, 0.72);
}

.darkroom-msgbox.el-message-box {
  --el-messagebox-width: min(92vw, 440px);
  background: linear-gradient(180deg, rgba(18, 20, 28, 0.98), rgba(12, 13, 16, 0.96)) !important;
  border: 1px solid rgba(239, 231, 214, 0.16) !important;
  border-radius: var(--radius-xl, 22px) !important;
  box-shadow: 0 28px 80px rgba(0, 0, 0, 0.75) !important;
  backdrop-filter: blur(10px);
}

.darkroom-msgbox .el-message-box__header {
  padding-bottom: 6px;
}

.darkroom-msgbox .el-message-box__title {
  color: rgba(242, 196, 109, 0.95) !important;
  font-family: var(--font-title, 'ZCOOL XiaoWei', serif);
  font-weight: 400;
  letter-spacing: 0.6px;
}

.darkroom-msgbox .el-message-box__content {
  padding-top: 4px;
}

.darkroom-msgbox .el-message-box__message {
  color: rgba(239, 231, 214, 0.84) !important;
  font-family: var(--font-body, 'LXGW WenKai', serif);
  font-size: 14px;
  line-height: 1.65;
}

.darkroom-msgbox .darkroom-msgbox-body p {
  margin: 0;
}

.darkroom-msgbox .darkroom-msgbox-em {
  color: rgba(240, 75, 58, 0.98) !important;
  font-weight: 600;
}

.darkroom-msgbox .darkroom-msgbox-code {
  color: rgba(240, 75, 58, 1) !important;
  font-weight: 700;
  font-family: var(--font-mono, 'Victor Mono', ui-monospace, monospace);
  letter-spacing: 0.08em;
  font-size: 1.05em;
}

.darkroom-msgbox .el-message-box__btns {
  padding-top: 14px;
}

.darkroom-msgbox .el-button--primary {
  background: linear-gradient(180deg, rgba(25, 179, 165, 0.32), rgba(25, 179, 165, 0.12)) !important;
  border-color: rgba(25, 179, 165, 0.5) !important;
  color: rgba(239, 231, 214, 0.94) !important;
  font-family: var(--font-ui, 'ZCOOL QingKe HuangYou', cursive);
  letter-spacing: 0.85px;
}

.darkroom-msgbox .el-button--primary:hover {
  background: linear-gradient(180deg, rgba(25, 179, 165, 0.42), rgba(25, 179, 165, 0.18)) !important;
  border-color: rgba(25, 179, 165, 0.65) !important;
  color: rgba(252, 250, 242, 0.98) !important;
}
</style>
