import { ref } from 'vue'
import { ElNotification } from 'element-plus'
import { useUserStore } from '@/stores/user'

let socket = null
const listeners = new Set()
let reconnectTimer = null
let reconnectAttempt = 0
let authFailureStreak = 0
const MAX_RECONNECT_DELAY_MS = 30000
const MAX_AUTH_FAILURES_BEFORE_LOGOUT = 2

/** 供 UI 展示：disconnected | connecting | connected */
export const practicePaperWsState = ref('disconnected')

function wsStateLabel(readyState) {
  const map = {
    0: 'CONNECTING',
    1: 'OPEN',
    2: 'CLOSING',
    3: 'CLOSED',
  }
  return map[readyState] ?? String(readyState)
}

function buildWsUrl(token) {
  const proto = window.location.protocol === 'https:' ? 'wss' : 'ws'
  return `${proto}://${window.location.host}/ws/practice-paper?token=${encodeURIComponent(token)}`
}

function clearReconnectTimer() {
  if (reconnectTimer != null) {
    clearTimeout(reconnectTimer)
    reconnectTimer = null
  }
}

function scheduleReconnect() {
  const user = useUserStore()
  if (!user.token) return
  if (reconnectTimer != null) return
  const delay = Math.min(1000 * 2 ** reconnectAttempt, MAX_RECONNECT_DELAY_MS)
  reconnectAttempt += 1
  reconnectTimer = setTimeout(() => {
    reconnectTimer = null
    openSocket()
  }, delay)
}

function dispatchPayload(payload) {
  listeners.forEach((fn) => {
    try {
      fn(payload)
    } catch (err) {
      console.error('[PracticePaperWS] listener error', err)
    }
  })
}

function openSocket() {
  const user = useUserStore()
  if (!user.token) {
    practicePaperWsState.value = 'disconnected'
    return
  }
  if (socket && (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CONNECTING)) {
    return
  }

  practicePaperWsState.value = 'connecting'
  socket = new WebSocket(buildWsUrl(user.token))

  socket.onopen = () => {
    reconnectAttempt = 0
    authFailureStreak = 0
    practicePaperWsState.value = 'connected'
    console.info('[PracticePaperWS] 连接成功', {
      userId: user.userId || null,
      state: wsStateLabel(socket.readyState),
    })
  }

  socket.onmessage = (event) => {
    try {
      const payload = JSON.parse(event.data)
      console.info('[PracticePaperWS] 收到推送', {
        paperId: payload?.paperId,
        status: payload?.status,
        topic: payload?.topic,
        type: payload?.type,
      })
      dispatchPayload(payload)
    } catch (err) {
      console.error('[PracticePaperWS] 解析推送失败', { raw: event.data, reason: err?.message })
    }
  }

  socket.onerror = () => {
    console.error('[PracticePaperWS] 连接错误', {
      userId: user.userId || null,
      state: socket ? wsStateLabel(socket.readyState) : 'UNKNOWN',
    })
  }

  socket.onclose = (event) => {
    console.warn('[PracticePaperWS] 连接断开', {
      userId: user.userId || null,
      code: event.code,
      reason: event.reason || '(无原因)',
      wasClean: event.wasClean,
    })
    socket = null
    practicePaperWsState.value = 'disconnected'
    const likelyAuthFailure = event.code === 1008 || event.code === 1002 || event.code === 1006
    if (likelyAuthFailure && useUserStore().token) {
      authFailureStreak += 1
      if (authFailureStreak >= MAX_AUTH_FAILURES_BEFORE_LOGOUT) {
        authFailureStreak = 0
        clearReconnectTimer()
        useUserStore().logout()
        console.warn('[PracticePaperWS] token 无效，已清除本地登录态，请重新登录')
        return
      }
    }
    if (useUserStore().token) {
      scheduleReconnect()
    }
  }
}

/**
 * 登录后保持长连接（建议在 App 根组件调用）；练习室页只订阅消息即可。
 */
export function ensurePracticePaperWsConnected() {
  clearReconnectTimer()
  reconnectAttempt = 0
  openSocket()
}

/** 登出时关闭连接；订阅方须自行 unsubscribe */
export function disconnectPracticePaperWsCompletely() {
  clearReconnectTimer()
  reconnectAttempt = 0
  if (socket) {
    socket.close()
    socket = null
  }
  practicePaperWsState.value = 'disconnected'
}

/** 订阅出卷完成推送；返回取消订阅函数 */
export function subscribePracticePaperWs(handler) {
  if (typeof handler !== 'function') {
    return () => {}
  }
  listeners.add(handler)
  return () => listeners.delete(handler)
}

/** @deprecated 请用 subscribePracticePaperWs + ensurePracticePaperWsConnected */
export function connectPracticePaperWs(handler) {
  if (typeof handler === 'function') {
    listeners.add(handler)
  }
  ensurePracticePaperWsConnected()
}

/** @deprecated 请用 subscribe 返回的取消函数 */
export function disconnectPracticePaperWs(handler) {
  if (typeof handler === 'function') {
    listeners.delete(handler)
  }
}

function paperModeLabel(includeAnswers) {
  return includeAnswers ? '研读卷（含参考答案）' : '闭卷卷（仅题目）'
}

/**
 * 全局醒目通知（练习室外也会弹）；练习室页可再展示顶栏条。
 */
export function notifyPracticePaperReady(payload, { onView } = {}) {
  if (payload?.type !== 'exam_paper_ready' || payload.paperId == null) return

  const topic = (payload.topic || '').trim() || `试卷 #${payload.paperId}`
  const mode = paperModeLabel(payload.includeAnswers)
  const failed = payload.status === 'failed'

  ElNotification({
    title: failed ? '试卷生成失败' : '试卷已生成完成',
    message: failed
      ? `${topic}（${mode}）\n${payload.errorMessage || '请稍后重试或重新生成'}`
      : `${topic}（${mode}）\n点击下方按钮可在练习室查看。`,
    type: failed ? 'error' : 'success',
    position: 'top-right',
    duration: failed ? 12000 : 0,
    showClose: true,
    dangerouslyUseHTMLString: false,
    onClick: () => {
      if (!failed && typeof onView === 'function') {
        onView(payload)
      }
    },
  })
}
