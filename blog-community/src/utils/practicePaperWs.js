import { useUserStore } from '@/stores/user'

let socket = null
const listeners = new Set()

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

export function connectPracticePaperWs(handler) {
  if (typeof handler === 'function') {
    listeners.add(handler)
  }
  const user = useUserStore()
  const userId = user.userId || null
  if (!user.token) {
    console.warn('[PracticePaperWS] 未登录，跳过连接', { userId })
    return
  }
  if (socket && (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CONNECTING)) {
    return
  }
  socket = new WebSocket(buildWsUrl(user.token))
  socket.onopen = () => {
    console.info('[PracticePaperWS] 连接成功', {
      userId,
      readyState: socket.readyState,
      state: wsStateLabel(socket.readyState),
    })
  }
  socket.onmessage = (event) => {
    try {
      const payload = JSON.parse(event.data)
      console.info('[PracticePaperWS] 收到推送', {
        userId,
        paperId: payload?.paperId,
        status: payload?.status,
        includeAnswers: payload?.includeAnswers,
        type: payload?.type,
      })
      listeners.forEach((fn) => fn(payload))
    } catch (err) {
      console.error('[PracticePaperWS] 解析推送失败', { userId, raw: event.data, reason: err?.message })
    }
  }
  socket.onerror = () => {
    console.error('[PracticePaperWS] 连接错误', {
      userId,
      readyState: socket?.readyState,
      state: socket ? wsStateLabel(socket.readyState) : 'UNKNOWN',
    })
  }
  socket.onclose = (event) => {
    console.warn('[PracticePaperWS] 连接断开', {
      userId,
      code: event.code,
      reason: event.reason || '(无原因)',
      wasClean: event.wasClean,
    })
    socket = null
  }
}

export function disconnectPracticePaperWs(handler) {
  if (typeof handler === 'function') {
    listeners.delete(handler)
  }
  if (listeners.size === 0 && socket) {
    const user = useUserStore()
    console.info('[PracticePaperWS] 主动关闭连接', { userId: user.userId || null })
    socket.close()
    socket = null
  }
}
