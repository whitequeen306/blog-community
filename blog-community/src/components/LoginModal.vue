<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'

import api from '@/api'
import { useUserStore } from '@/stores/user'
import { confirmSmsCodeDisclaimer } from '@/utils/smsCodeDisclaimer'

/**
 * 登录弹窗
 * - 用于游客点击点赞/关注/秒杀等需要登录的功能
 * - 登录成功后关闭弹窗，并自动执行刚才想做的操作（通过 onSuccess 回调）
 */

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  title: { type: String, default: '请先登录' },
  onSuccess: { type: Function, default: null },
})
const emit = defineEmits(['update:modelValue'])

const user = useUserStore()

const open = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v),
})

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

watch(
  () => open.value,
  (v) => {
    if (!v) {
      form.code = ''
      form.password = ''
      forgotForm.code = ''
      forgotVisible.value = false
      stopTimer()
      stopForgotTimer()
    }
  },
)

function stopTimer() {
  if (timer) {
    clearInterval(timer)
    timer = null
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

function stopForgotTimer() {
  if (forgotTimer) {
    clearInterval(forgotTimer)
    forgotTimer = null
  }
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
  if (!(await confirmSmsCodeDisclaimer())) return
  loadingCode.value = true
  try {
    const { data } = await api.post('/user/code', { phone: form.phone })
    if (data.code !== 0) throw new Error(data.message || '获取验证码失败')
    ElMessage.success(data.message || '验证码已发送，请填写')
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
    open.value = false
    // 登录成功后执行回调
    if (typeof props.onSuccess === 'function') {
      await Promise.resolve(props.onSuccess())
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
  if (!(await confirmSmsCodeDisclaimer())) return
  forgotLoading.value = true
  try {
    const { data } = await api.post('/user/code', { phone: forgotForm.phone })
    if (data.code !== 0) throw new Error(data.message || '获取验证码失败')
    ElMessage.success(data.message || '验证码已发送，请填写')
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
    ElMessage.success(data.data || '密码已重置为123456')
    forgotVisible.value = false
  } catch (e) {
    ElMessage.error(e?.message || '重置失败')
  } finally {
    forgotLoading.value = false
  }
}
</script>

<template>
  <el-dialog v-model="open" :title="title" width="min(92vw, 420px)" :close-on-click-modal="false">
    <div class="wrap">
      <div class="hint">游客访问策略：未登录不可点赞/关注/秒杀/访问关注与个人页。</div>

      <el-form label-position="top">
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

        <el-button class="login" type="primary" :loading="loadingLogin" @click="login">登录</el-button>
        <button type="button" class="forgot-link" @click="openForgot">忘记密码？</button>
      </el-form>

      <div class="tip">未注册用户会自动创建账号（初始密码默认123456）</div>
    </div>
  </el-dialog>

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
      <el-button type="primary" :loading="forgotLoading" @click="resetPassword">重置为123456</el-button>
    </template>
  </el-dialog>
</template>

<style scoped lang="scss">
.wrap {
  padding-top: 2px;
}

.hint {
  font-family: var(--font-ui);
  letter-spacing: 0.6px;
  font-size: 12px;
  color: rgba(239, 231, 214, 0.68);
  margin-bottom: 10px;
  padding: 8px 10px;
  border-radius: var(--radius-md);
  border: 1px solid var(--line);
  background: rgba(239, 231, 214, 0.05);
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

.login {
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
