<script setup>
import { nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { UploadFilled } from '@element-plus/icons-vue'

import api, { shouldSilenceError } from '@/api'
import { renderAssistantMarkdown } from '@/utils/assistantMarkdown'

/** 避免「挂载拉列表」与「上传后刷新」并发时后者被 return 掉，导致一直显示暂无文档 */
let docsLoadGen = 0
let docsLoadInflight = 0

const state = reactive({
  loadingDocs: false,
  uploadingDoc: false,
  docs: [],
  page: 1,
  size: 10,
  total: 0,
  hasMore: false,
  asking: false,
  sessionsLoading: false,
  sessions: [],
  sessPage: 1,
  sessHasMore: false,
  messagesLoading: false,
})

const currentSessionId = ref(null)
const input = ref('')
const messagesEndRef = ref(null)
const chatScrollRef = ref(null)

function extractApiErrorMessage(e, fallback) {
  const fromBody = e?.response?.data?.message
  if (fromBody && typeof fromBody === 'string') return fromBody
  return e?.message || fallback
}

function scrollChatToBottom() {
  nextTick(() => {
    const el = chatScrollRef.value
    if (el) el.scrollTop = el.scrollHeight
  })
}

function assistantMessageHtml(content) {
  return renderAssistantMarkdown(content)
}

async function loadDocs({ reset = false } = {}) {
  if (state.loadingDocs && !reset) return
  const gen = ++docsLoadGen
  docsLoadInflight += 1
  state.loadingDocs = true
  try {
    const page = reset ? 1 : state.page
    const { data } = await api.get('/assistant/documents', { params: { page, size: state.size } })
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    if (gen !== docsLoadGen) return
    const payload = data.data || {}
    const list = payload.list || []
    state.docs = reset ? list : [...state.docs, ...list]
    state.total = Number(payload.total || 0)
    state.page = Number(payload.page || page) + 1
    state.hasMore = Boolean(payload.hasMore)
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(extractApiErrorMessage(e, '加载失败'))
  } finally {
    docsLoadInflight -= 1
    if (docsLoadInflight <= 0) {
      docsLoadInflight = 0
      state.loadingDocs = false
    }
  }
}

async function loadSessions({ reset = false } = {}) {
  if (state.sessionsLoading) return
  state.sessionsLoading = true
  try {
    const page = reset ? 1 : state.sessPage
    const { data } = await api.get('/assistant/sessions', { params: { page, size: 30 } })
    if (data.code !== 0) throw new Error(data.message || '加载会话失败')
    const payload = data.data || {}
    const list = payload.list || []
    state.sessions = reset ? list : [...state.sessions, ...list]
    state.sessPage = Number(payload.page || page) + 1
    state.sessHasMore = Boolean(payload.hasMore)
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(extractApiErrorMessage(e, '加载会话失败'))
  } finally {
    state.sessionsLoading = false
  }
}

async function loadMessages(sessionId) {
  if (sessionId == null) return
  state.messagesLoading = true
  try {
    const { data } = await api.get(`/assistant/sessions/${sessionId}/messages`)
    if (data.code !== 0) throw new Error(data.message || '加载消息失败')
    const list = data.data?.list || []
    messages.value = list
    scrollChatToBottom()
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(extractApiErrorMessage(e, '加载消息失败'))
  } finally {
    state.messagesLoading = false
  }
}

const messages = ref([])

async function selectSession(id) {
  currentSessionId.value = id
  await loadMessages(id)
}

async function newSession() {
  try {
    const { data } = await api.post('/assistant/sessions', {})
    if (data.code !== 0) throw new Error(data.message || '创建失败')
    const sid = data.data?.sessionId
    if (sid == null) throw new Error('未返回会话 id')
    await loadSessions({ reset: true })
    await selectSession(sid)
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(extractApiErrorMessage(e, '新建会话失败'))
  }
}

function uploadFileName(raw) {
  const f = raw?.raw ?? raw
  return f?.name || raw?.name || '文档.md'
}

async function onUpload({ file }) {
  state.uploadingDoc = true
  const fd = new FormData()
  fd.append('file', file)
  try {
    const { data } = await api.post('/assistant/documents', fd, {
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 120_000,
    })
    if (data.code !== 0) throw new Error(data.message || '上传失败')
    const meta = data.data || {}
    const id = meta.documentId
    const st = meta.status || 'processing'
    if (id != null) {
      const name = uploadFileName(file)
      const rest = state.docs.filter((d) => d.id !== id)
      state.docs = [
        {
          id,
          originName: name,
          mimeType: 'text/markdown',
          status: st,
          fileId: meta.fileId,
          createTime: new Date().toISOString(),
        },
        ...rest,
      ]
    }
    if (st === 'ready') {
      ElMessage.success('文档已解析并入库，可开始检索问答')
    } else if (st === 'failed') {
      ElMessage.warning('文档已保存但解析失败，请查看列表状态或更换文件后重试')
    } else {
      ElMessage.success('文档已接收，正在入库…')
    }
    // 上传接口已同步跑完解析；「写入索引」文案只覆盖 HTTP 阶段，列表刷新用 loadingDocs
    state.uploadingDoc = false
    await loadDocs({ reset: true })
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(extractApiErrorMessage(e, '上传失败'))
  } finally {
    state.uploadingDoc = false
  }
}

async function removeDoc(row) {
  try {
    const { data } = await api.delete(`/assistant/documents/${row.id}`)
    if (data.code !== 0) throw new Error(data.message || '删除失败')
    ElMessage.success('已删除')
    await loadDocs({ reset: true })
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(extractApiErrorMessage(e, '删除失败'))
  }
}

async function send() {
  const q = input.value.trim()
  if (!q) {
    ElMessage.warning('请输入内容')
    return
  }
  if (currentSessionId.value == null) {
    await newSession()
    if (currentSessionId.value == null) return
  }
  state.asking = true
  const sid = currentSessionId.value
  const optimistic = { id: `tmp-${Date.now()}`, role: 'user', content: q, createTime: '' }
  messages.value = [...messages.value, optimistic]
  input.value = ''
  scrollChatToBottom()
  try {
    const { data } = await api.post(
      '/assistant/query',
      { sessionId: sid, question: q },
      { timeout: 120_000 },
    )
    if (data.code !== 0) throw new Error(data.message || '请求失败')
    const text = data.data?.answer ?? ''
    const newSid = data.data?.sessionId
    if (newSid != null && newSid !== sid) {
      currentSessionId.value = newSid
    }
    await loadMessages(currentSessionId.value)
    await loadSessions({ reset: true })
  } catch (e) {
    messages.value = messages.value.filter((m) => m.id !== optimistic.id)
    if (shouldSilenceError(e)) return
    ElMessage.error(extractApiErrorMessage(e, '发送失败'))
  } finally {
    state.asking = false
    scrollChatToBottom()
  }
}

watch(currentSessionId, () => scrollChatToBottom())

onMounted(async () => {
  await loadDocs({ reset: true })
  await loadSessions({ reset: true })
  if (state.sessions.length) {
    await selectSession(state.sessions[0].id)
  } else {
    await newSession()
  }
})
</script>

<template>
  <div class="page assistant-rag">
    <section class="paper-card rise-in panel intro">
      <h2>文档助教（RAG + 多轮会话）</h2>
      <p>
        仅支持上传 <strong>UTF-8 的 Markdown（.md）</strong>，服务端按<strong>大纲主题</strong>（标题路径 + 正文）分块后写入 <strong>MySQL</strong> 与
        <strong>Milvus</strong>；对话按「会话」保留历史。检索为
        <strong>多查询扩展 + 稠密向量粗召回 + 词面通道 + RRF 混合 + DashScope Rerank</strong>（配置见
        <code>spring.ai.dashscope</code> 与 <code>app.rag.retrieval</code>）。
      </p>
      <router-link class="head-link" to="/practice-room">返回练习室</router-link>
    </section>

    <div class="rag-layout">
      <aside class="paper-card rise-in panel session-aside">
        <div class="aside-head">
          <h3>会话</h3>
          <el-button size="small" type="primary" plain @click="newSession">新对话</el-button>
        </div>
        <div v-loading="state.sessionsLoading" class="session-list">
          <button
            v-for="s in state.sessions"
            :key="s.id"
            type="button"
            class="session-item"
            :class="{ active: s.id === currentSessionId }"
            @click="selectSession(s.id)"
          >
            <span class="session-title">{{ s.title || `会话 #${s.id}` }}</span>
            <span class="session-time">{{ s.createTime }}</span>
          </button>
          <div v-if="!state.sessions.length && !state.sessionsLoading" class="empty-sess">暂无会话</div>
        </div>
        <el-button
          v-if="state.sessHasMore"
          class="sess-more"
          size="small"
          text
          :loading="state.sessionsLoading"
          @click="loadSessions"
        >
          加载更多会话
        </el-button>
      </aside>

      <div class="main-col">
        <section class="paper-card rise-in panel chat-panel">
          <div class="chat-head">
            <h3>对话</h3>
            <span v-if="currentSessionId" class="sess-id">#{{ currentSessionId }}</span>
          </div>
          <div ref="chatScrollRef" v-loading="state.messagesLoading" class="chat-scroll">
            <div v-for="m in messages" :key="m.id" class="msg-row" :class="'msg--' + m.role">
              <div class="msg-bubble notranslate" translate="no">
                <div class="msg-role">{{ m.role === 'user' ? '你' : m.role === 'assistant' ? '助教' : m.role }}</div>
                <div
                  v-if="m.role === 'assistant'"
                  class="msg-text msg-md"
                  v-html="assistantMessageHtml(m.content)"
                />
                <div v-else class="msg-text">{{ m.content }}</div>
              </div>
            </div>
            <div v-if="!messages.length && !state.messagesLoading" class="chat-empty">发一条消息开始对话。</div>
            <div ref="messagesEndRef" />
          </div>
          <div class="composer">
            <el-input
              v-model="input"
              type="textarea"
              :rows="3"
              maxlength="4000"
              show-word-limit
              placeholder="输入问题…（同一会话内会保留上文）"
              class="notranslate"
              translate="no"
              @keydown.enter.exact.prevent="send"
            />
            <el-button type="primary" :loading="state.asking" :disabled="state.asking" @click="send">发送</el-button>
          </div>
        </section>

        <section class="paper-card rise-in panel">
          <h3>上传文档</h3>
          <el-upload
            drag
            :show-file-list="false"
            :disabled="state.uploadingDoc"
            :http-request="onUpload"
            accept=".md,.markdown"
          >
            <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
            <div class="el-upload__text">拖拽 Markdown 到此处，或 <em>点击选择</em></div>
            <template #tip>
              <p class="upload-tip">
                仅支持 <strong>.md</strong>（UTF-8）。其它格式请先转为 Markdown 后再上传。
              </p>
              <p v-if="state.uploadingDoc" class="upload-busy">正在上传…</p>
            </template>
          </el-upload>

          <div v-loading="state.loadingDocs" class="doc-list">
            <div v-if="!state.docs.length && !state.loadingDocs && !state.uploadingDoc" class="empty">暂无文档。</div>
            <div v-for="d in state.docs" :key="d.id" class="doc-row">
              <div class="doc-meta">
                <span class="name">{{ d.originName }}</span>
                <span class="doc-status-wrap">
                  <el-tag v-if="d.status === 'ready'" type="success" size="small" effect="plain">已就绪</el-tag>
                  <el-tag v-else-if="d.status === 'processing'" type="warning" size="small" effect="plain" class="tag-pulse">解析中</el-tag>
                  <el-tag v-else-if="d.status === 'failed'" type="danger" size="small" effect="plain">失败</el-tag>
                  <el-tag v-else size="small" effect="plain">{{ d.status }}</el-tag>
                </span>
              </div>
              <el-button size="small" type="danger" plain @click="removeDoc(d)">删除</el-button>
            </div>
          </div>
          <div v-if="state.hasMore" class="more">
            <el-button size="small" @click="loadDocs">加载更多</el-button>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.assistant-rag {
  padding-bottom: 110px;
  max-width: 1100px;
  margin: 0 auto;
}
.panel {
  margin-top: 12px;
  padding: 16px;
}
.intro {
  p {
    margin: 8px 0 12px;
    line-height: 1.55;
    color: var(--text-dim);
    font-size: 14px;
  }
}
.head-link {
  font-size: 14px;
  color: rgba(25, 179, 165, 0.95);
  text-decoration: none;
}
.head-link:hover {
  text-decoration: underline;
}
.rag-layout {
  display: grid;
  grid-template-columns: 240px 1fr;
  gap: 12px;
  align-items: start;
}
@media (max-width: 860px) {
  .rag-layout {
    grid-template-columns: 1fr;
  }
}
.session-aside {
  position: sticky;
  top: 12px;
}
.aside-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  h3 {
    margin: 0;
    font-size: 16px;
  }
}
.session-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 420px;
  overflow-y: auto;
}
.session-item {
  text-align: left;
  width: 100%;
  padding: 10px 10px;
  border-radius: 10px;
  border: 1px solid var(--line);
  background: rgba(12, 14, 18, 0.45);
  color: var(--text);
  cursor: pointer;
  font: inherit;
  transition: border-color 0.15s, background 0.15s;
}
.session-item:hover {
  border-color: rgba(239, 231, 214, 0.28);
  background: rgba(239, 231, 214, 0.05);
}
.session-item.active {
  border-color: rgba(239, 231, 214, 0.38);
  background: rgba(239, 231, 214, 0.08);
}
.session-title {
  display: block;
  font-size: 13px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.session-time {
  display: block;
  font-size: 11px;
  color: var(--text-faint);
  margin-top: 4px;
}
.empty-sess {
  font-size: 13px;
  color: var(--text-dim);
  padding: 8px 0;
}
.sess-more {
  margin-top: 8px;
}
.main-col {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}
.chat-panel {
  min-height: 420px;
  display: flex;
  flex-direction: column;
}
.chat-head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
  h3 {
    margin: 0;
    font-size: 16px;
  }
}
.sess-id {
  font-size: 12px;
  color: var(--text-faint);
}
.chat-scroll {
  flex: 1;
  min-height: 260px;
  max-height: 52vh;
  overflow-y: auto;
  padding: 8px 4px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: rgba(10, 12, 16, 0.35);
}
.chat-empty {
  font-size: 13px;
  color: var(--text-dim);
  padding: 16px;
}
.msg-row {
  display: flex;
  margin-bottom: 12px;
}
.msg--user {
  justify-content: flex-end;
}
.msg--assistant {
  justify-content: flex-start;
}
.msg-bubble {
  max-width: 88%;
  padding: 10px 12px;
  border-radius: 12px;
  border: 1px solid var(--line);
  background: rgba(16, 18, 25, 0.75);
}
.msg--user .msg-bubble {
  border-color: rgba(239, 231, 214, 0.22);
  background: rgba(239, 231, 214, 0.07);
}
.msg-role {
  font-size: 11px;
  color: var(--text-faint);
  margin-bottom: 4px;
}
.msg-text {
  font-size: 14px;
  line-height: 1.55;
  color: rgba(239, 231, 214, 0.92);
  white-space: pre-wrap;
}
.msg-md {
  white-space: normal;
  word-break: break-word;
}
.msg-md :deep(p) {
  margin: 0 0 0.65em;
}
.msg-md :deep(p:last-child) {
  margin-bottom: 0;
}
.msg-md :deep(ol),
.msg-md :deep(ul) {
  margin: 0.35em 0 0.75em;
  padding-left: 1.35em;
}
.msg-md :deep(li) {
  margin: 0.25em 0;
}
.msg-md :deep(strong) {
  font-weight: 600;
  color: rgba(239, 231, 214, 0.98);
}
.msg-md :deep(code) {
  font-size: 0.92em;
  padding: 0.1em 0.35em;
  border-radius: 4px;
  background: rgba(0, 0, 0, 0.35);
  border: 1px solid rgba(239, 231, 214, 0.12);
}
.msg-md :deep(pre) {
  margin: 0.5em 0 0.75em;
  padding: 10px 12px;
  border-radius: 8px;
  overflow-x: auto;
  background: rgba(0, 0, 0, 0.4);
  border: 1px solid var(--line);
}
.msg-md :deep(pre code) {
  padding: 0;
  border: none;
  background: transparent;
}
.msg-md :deep(table) {
  width: 100%;
  margin: 0.5em 0 0.75em;
  border-collapse: collapse;
  font-size: 13px;
}
.msg-md :deep(th),
.msg-md :deep(td) {
  border: 1px solid var(--line);
  padding: 6px 8px;
  text-align: left;
}
.msg-md :deep(th) {
  background: rgba(239, 231, 214, 0.06);
}
.msg-md :deep(h1),
.msg-md :deep(h2),
.msg-md :deep(h3),
.msg-md :deep(h4) {
  margin: 0.75em 0 0.4em;
  font-size: 15px;
  font-weight: 600;
  color: rgba(239, 231, 214, 0.96);
}
.msg-md :deep(hr) {
  border: none;
  border-top: 1px solid var(--line);
  margin: 0.75em 0;
}
.composer {
  margin-top: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: stretch;
}
@media (min-width: 560px) {
  .composer {
    flex-direction: row;
    align-items: flex-end;
  }
  .composer .el-button {
    flex-shrink: 0;
  }
}
.upload-tip {
  margin-top: 8px;
  font-size: 12px;
  color: var(--text-dim);
}
.upload-busy {
  margin-top: 6px;
  font-size: 13px;
  color: rgba(25, 179, 165, 0.95);
}
.doc-list {
  margin-top: 16px;
  display: grid;
  gap: 8px;
}
.doc-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 10px;
}
.doc-meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}
.doc-meta .name {
  font-weight: 600;
  font-size: 14px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.doc-status-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.tag-pulse {
  animation: rag-status-pulse 1.2s ease-in-out infinite;
}
@keyframes rag-status-pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.65;
  }
}
.empty {
  font-size: 13px;
  color: var(--text-dim);
}
.more {
  margin-top: 10px;
}
h2 {
  margin: 0 0 6px;
}
</style>
