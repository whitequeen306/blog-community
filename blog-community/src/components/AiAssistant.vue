<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { ChatDotRound, CloseBold } from '@element-plus/icons-vue'
import { useRouter, useRoute } from 'vue-router'

import { useUserStore } from '@/stores/user'

const user = useUserStore()
const router = useRouter()
const route = useRoute()
const SESSION_KEY_PREFIX = 'blog-community-ai-session-id:'
const POSITION_KEY = 'blog-community-ai-assistant-pos'
const visible = ref(false)
const sending = ref(false)
const input = ref('')
const scrollRef = ref(null)
const rootRef = ref(null)
const isDragging = ref(false)
const pos = reactive({
  x: 0,
  y: 0,
})
const drag = reactive({
  pointerId: null,
  startClientX: 0,
  startClientY: 0,
  originX: 0,
  originY: 0,
  moved: false,
})

const state = reactive({
  messages: [
    { role: 'assistant', content: '你好，我是暗房AI助手。你可以问我站内功能、VIP、热门内容等问题。' },
  ],
})

const sessionId = ref(loadSessionId())

const canSend = computed(() => !!input.value.trim() && !sending.value)
const rootStyle = computed(() => ({
  right: 'auto',
  bottom: 'auto',
  left: `${pos.x}px`,
  top: `${pos.y}px`,
}))

function toggle() {
  if (drag.moved) {
    drag.moved = false
    return
  }
  if (!user.isLogin) {
    const redirect = route.fullPath && route.fullPath !== '/login' ? route.fullPath : '/'
    ElMessage.info('AI 助手需要登录后使用')
    router.push({ path: '/login', query: { redirect } })
    return
  }
  visible.value = !visible.value
  if (visible.value) nextTick(scrollToBottom)
}

function scrollToBottom() {
  const el = scrollRef.value
  if (!el) return
  el.scrollTop = el.scrollHeight + 200
}

function loadSessionId() {
  const uidPart = user.userId ? String(user.userId) : 'guest'
  const key = `${SESSION_KEY_PREFIX}${uidPart}`
  try {
    const existing = localStorage.getItem(key)
    if (existing) return existing
    const generated = `s-${uidPart}-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
    localStorage.setItem(key, generated)
    return generated
  } catch {
    return `s-${uidPart}-${Date.now()}`
  }
}

watch(
  () => user.userId,
  () => {
    sessionId.value = loadSessionId()
  },
)

function restorePosition() {
  try {
    const raw = localStorage.getItem(POSITION_KEY)
    if (raw) {
      const saved = JSON.parse(raw)
      const x = Number(saved?.x)
      const y = Number(saved?.y)
      if (Number.isFinite(x) && Number.isFinite(y)) {
        pos.x = x
        pos.y = y
        clampPosition()
        return
      }
    }
  } catch {
    // ignore
  }
  pos.x = Math.max(8, window.innerWidth - 152)
  pos.y = Math.max(8, window.innerHeight - 160)
}

function persistPosition() {
  try {
    localStorage.setItem(POSITION_KEY, JSON.stringify({ x: pos.x, y: pos.y }))
  } catch {
    // ignore
  }
}

function clampPosition() {
  const width = rootRef.value?.offsetWidth || 130
  const height = rootRef.value?.offsetHeight || 56
  const maxX = Math.max(8, window.innerWidth - width - 8)
  const maxY = Math.max(8, window.innerHeight - height - 8)
  pos.x = Math.min(Math.max(8, pos.x), maxX)
  pos.y = Math.min(Math.max(8, pos.y), maxY)
}

function onDragStart(e) {
  if (e.button != null && e.button !== 0) return
  if (typeof e.pointerId === 'number') drag.pointerId = e.pointerId
  isDragging.value = true
  drag.startClientX = e.clientX
  drag.startClientY = e.clientY
  drag.originX = pos.x
  drag.originY = pos.y
  drag.moved = false
  window.addEventListener('pointermove', onDragMove)
  window.addEventListener('pointerup', onDragEnd)
  window.addEventListener('pointercancel', onDragEnd)
}

function onDragMove(e) {
  if (!isDragging.value) return
  if (drag.pointerId != null && e.pointerId != null && e.pointerId !== drag.pointerId) return
  if (Math.abs(e.clientX - drag.startClientX) > 2 || Math.abs(e.clientY - drag.startClientY) > 2) {
    drag.moved = true
  }
  pos.x = drag.originX + (e.clientX - drag.startClientX)
  pos.y = drag.originY + (e.clientY - drag.startClientY)
  clampPosition()
}

function onDragEnd() {
  if (!isDragging.value) return
  isDragging.value = false
  drag.pointerId = null
  window.removeEventListener('pointermove', onDragMove)
  window.removeEventListener('pointerup', onDragEnd)
  window.removeEventListener('pointercancel', onDragEnd)
  persistPosition()
}

function onResize() {
  clampPosition()
  persistPosition()
}

async function send() {
  if (!user.isLogin) {
    const redirect = route.fullPath && route.fullPath !== '/login' ? route.fullPath : '/'
    ElMessage.info('AI 助手需要登录后使用')
    router.push({ path: '/login', query: { redirect } })
    return
  }
  const text = input.value.trim()
  if (!text || sending.value) return
  input.value = ''
  state.messages.push({ role: 'user', content: text })
  const aiMsg = { role: 'assistant', content: '' }
  state.messages.push(aiMsg)
  sending.value = true
  await nextTick()
  scrollToBottom()

  try {
    const payload = {
      sessionId: sessionId.value,
      message: text,
    }

    const headers = { 'Content-Type': 'application/json' }
    if (user.token) headers.Authorization = `Bearer ${user.token}`

    const resp = await fetch('/api/chat/stream', {
      method: 'POST',
      headers,
      body: JSON.stringify(payload),
    })
    if (!resp.ok || !resp.body) throw new Error('AI服务暂不可用')

    const reader = resp.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let buffer = ''

    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })

      let idx
      while ((idx = buffer.indexOf('\n\n')) >= 0) {
        const block = buffer.slice(0, idx)
        buffer = buffer.slice(idx + 2)
        const lines = block.split('\n')
        let event = ''
        let data = ''
        for (const line of lines) {
          if (line.startsWith('event:')) event = line.slice(6).trim()
          if (line.startsWith('data:')) data += line.slice(5)
        }
        if (event === 'chunk') {
          aiMsg.content += data
          await nextTick()
          scrollToBottom()
        } else if (event === 'error') {
          throw new Error(data || 'AI服务暂不可用')
        } else if (event === 'done') {
          break
        }
      }
    }

    if (!aiMsg.content.trim()) {
      aiMsg.content = '我暂时没有生成内容，请稍后再试。'
    }
  } catch (e) {
    aiMsg.content = '抱歉，AI助手暂时不可用，请稍后重试。'
    ElMessage.error(e?.message || 'AI服务异常')
  } finally {
    sending.value = false
    await nextTick()
    scrollToBottom()
  }
}

function onEnter(e) {
  if (e.shiftKey) return
  e.preventDefault()
  send()
}

onMounted(() => {
  restorePosition()
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  window.removeEventListener('pointermove', onDragMove)
  window.removeEventListener('pointerup', onDragEnd)
  window.removeEventListener('pointercancel', onDragEnd)
})
</script>

<template>
  <div ref="rootRef" class="ai-assistant" :style="rootStyle">
    <button class="robot-btn" type="button" @click="toggle" aria-label="打开AI助手" @pointerdown="onDragStart">
      <span class="robot-icon">
        <el-icon><ChatDotRound /></el-icon>
      </span>
      <span class="robot-text">
        <strong>AI 助手</strong>
        <small>在线解答</small>
      </span>
    </button>

    <transition name="fade-up">
      <section v-if="visible" class="panel paper-card">
        <header class="head">
          <div class="title">AI 助手</div>
          <button class="close" type="button" @click="toggle" aria-label="关闭">
            <el-icon><CloseBold /></el-icon>
          </button>
        </header>

        <main ref="scrollRef" class="body">
          <div
            v-for="(m, idx) in state.messages"
            :key="idx"
            class="msg"
            :class="m.role"
          >
            <template v-if="m.content">
              {{ m.content }}
            </template>
            <template v-else-if="sending && m.role === 'assistant'">
              <span class="thinking">
                <i class="spinner" />
                思考中...
              </span>
            </template>
          </div>
        </main>

        <footer class="foot">
          <textarea
            v-model="input"
            class="ipt"
            rows="2"
            placeholder="问我任何关于项目或功能的问题..."
            @keydown.enter="onEnter"
          />
          <button class="send" type="button" :disabled="!canSend" @click="send">
            {{ sending ? '思考中...' : '发送' }}
          </button>
        </footer>
      </section>
    </transition>
  </div>
</template>

<style scoped lang="scss">
.ai-assistant {
  position: fixed;
  z-index: 70;
  user-select: none;
}

.robot-btn {
  min-width: 126px;
  height: 54px;
  padding: 0 12px 0 8px;
  border-radius: var(--radius-lg);
  border: 1px solid rgba(25, 179, 165, 0.35);
  background: linear-gradient(180deg, rgba(25, 179, 165, 0.26), rgba(25, 179, 165, 0.12));
  color: rgba(223, 246, 242, 0.96);
  display: inline-flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  box-shadow: 0 10px 24px rgba(0, 0, 0, 0.35), inset 0 1px 0 rgba(255, 255, 255, 0.08);
  transition: transform var(--motion-fast) var(--motion-ease), border-color var(--motion-fast) var(--motion-ease),
    background var(--motion-fast) var(--motion-ease);
  touch-action: none;
}

.robot-btn:hover {
  border-color: rgba(25, 179, 165, 0.55);
  background: linear-gradient(180deg, rgba(25, 179, 165, 0.35), rgba(25, 179, 165, 0.16));
}

.robot-icon {
  width: 36px;
  height: 36px;
  border-radius: 12px;
  border: 1px solid rgba(25, 179, 165, 0.42);
  background: rgba(7, 45, 42, 0.55);
  display: grid;
  place-items: center;
  font-size: 20px;
}

.robot-text {
  display: grid;
  line-height: 1.05;
  text-align: left;

  strong {
    font-family: var(--font-ui);
    font-size: 13px;
    letter-spacing: 0.9px;
    color: rgba(235, 251, 248, 0.98);
    font-weight: 600;
  }

  small {
    margin-top: 3px;
    font-size: 11px;
    letter-spacing: 0.7px;
    color: rgba(207, 242, 236, 0.78);
  }
}

.panel {
  position: absolute;
  right: 0;
  bottom: 62px;
  width: min(92vw, 380px);
  height: min(72vh, 560px);
  display: grid;
  grid-template-rows: auto 1fr auto;
  overflow: hidden;
}

.head {
  padding: 10px 12px;
  border-bottom: 1px solid rgba(239, 231, 214, 0.1);
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.title {
  font-family: var(--font-title);
  letter-spacing: 0.8px;
}

.close {
  background: transparent;
  border: 0;
  color: rgba(239, 231, 214, 0.74);
  cursor: pointer;
  font-size: 16px;
}

.body {
  overflow: auto;
  padding: 12px;
  display: grid;
  gap: 10px;
}

.msg {
  max-width: 92%;
  white-space: pre-wrap;
  word-break: break-word;
  padding: 8px 10px;
  border-radius: var(--radius-md);
  font-size: 13px;
  line-height: 1.55;
}

.msg.user {
  justify-self: end;
  background: rgba(25, 179, 165, 0.18);
  border: 1px solid rgba(25, 179, 165, 0.28);
}

.msg.assistant {
  justify-self: start;
  background: rgba(239, 231, 214, 0.08);
  border: 1px solid rgba(239, 231, 214, 0.12);
}

.thinking {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: rgba(239, 231, 214, 0.82);
}

.spinner {
  width: 12px;
  height: 12px;
  border-radius: 999px;
  border: 2px solid rgba(239, 231, 214, 0.28);
  border-top-color: rgba(25, 179, 165, 0.9);
  animation: spin 0.8s linear infinite;
}

.foot {
  border-top: 1px solid rgba(239, 231, 214, 0.1);
  padding: 12px;
  display: grid;
  gap: 10px;
}

.ipt {
  width: 100%;
  resize: none;
  border-radius: var(--radius-md);
  border: 1px solid rgba(239, 231, 214, 0.14);
  background: rgba(0, 0, 0, 0.2);
  color: rgba(239, 231, 214, 0.92);
  padding: 8px;
  outline: none;
}

.send {
  justify-self: end;
  border: 1px solid rgba(25, 179, 165, 0.35);
  border-radius: var(--radius-md);
  background: rgba(25, 179, 165, 0.2);
  color: rgba(223, 246, 242, 0.96);
  padding: 6px 12px;
  cursor: pointer;
}

.send:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.fade-up-enter-active,
.fade-up-leave-active {
  transition: all var(--motion-fast) var(--motion-ease);
}
.fade-up-enter-from,
.fade-up-leave-to {
  opacity: 0;
  transform: translateY(8px);
}

@keyframes spin {
  from {
    transform: rotate(0);
  }
  to {
    transform: rotate(360deg);
  }
}
</style>
