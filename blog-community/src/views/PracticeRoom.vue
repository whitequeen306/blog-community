<script setup>
import { onMounted, reactive } from 'vue'
import { ElMessage } from 'element-plus'

import api, { shouldSilenceError } from '@/api'

const form = reactive({
  topic: '',
  questionCount: 10,
  questionTypes: ['choice'],
  difficulty: 'medium',
  includeAnswers: false,
})

const options = {
  types: [
    { label: '选择题', value: 'choice' },
    { label: '判断题', value: 'judge' },
    { label: '简答题', value: 'short' },
  ],
  difficulties: [
    { label: '简单', value: 'easy' },
    { label: '适中', value: 'medium' },
    { label: '困难', value: 'hard' },
  ],
}

const state = reactive({
  generating: false,
  loading: false,
  page: 1,
  size: 10,
  total: 0,
  hasMore: false,
  list: [],
  detailVisible: false,
  detailLoading: false,
  detail: null,
})

function difficultyText(value) {
  return options.difficulties.find((d) => d.value === value)?.label || value || '-'
}

function typeText(type) {
  return options.types.find((d) => d.value === type)?.label || type || '-'
}

function typeListText(types) {
  if (!Array.isArray(types) || !types.length) return '-'
  return types.map(typeText).join(' / ')
}

async function loadPapers({ reset = false } = {}) {
  if (state.loading) return
  state.loading = true
  try {
    const page = reset ? 1 : state.page
    const { data } = await api.get('/practice/papers', { params: { page, size: state.size } })
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    const payload = data.data || {}
    const list = payload.list || []
    state.list = reset ? list : [...state.list, ...list]
    state.total = Number(payload.total || 0)
    state.page = Number(payload.page || page) + 1
    state.hasMore = !!payload.hasMore
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载失败')
  } finally {
    state.loading = false
  }
}

async function generatePaper() {
  if (!form.topic.trim()) {
    ElMessage.warning('请输入主题')
    return
  }
  if (!form.questionTypes.length) {
    ElMessage.warning('至少选择一种题型')
    return
  }
  state.generating = true
  try {
    const { data } = await api.post('/practice/papers/generate', {
      topic: form.topic.trim(),
      questionCount: Number(form.questionCount),
      questionTypes: form.questionTypes,
      difficulty: form.difficulty,
      includeAnswers: form.includeAnswers,
    })
    if (data.code !== 0) throw new Error(data.message || '生成失败')
    ElMessage.success('试卷生成成功')
    await loadPapers({ reset: true })
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '生成失败')
  } finally {
    state.generating = false
  }
}

async function openDetail(id) {
  state.detailVisible = true
  state.detailLoading = true
  try {
    const { data } = await api.get(`/practice/papers/${id}`)
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    state.detail = data.data || null
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载失败')
    state.detailVisible = false
  } finally {
    state.detailLoading = false
  }
}

function triggerBlobDownload(blob, fileName) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}

async function downloadPaper(item) {
  try {
    const { data } = await api.get(`/practice/papers/${item.id}/download`, { responseType: 'blob' })
    triggerBlobDownload(data, `practice-paper-${item.id}.md`)
    ElMessage.success('开始下载')
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '下载失败')
  }
}

onMounted(async () => {
  await loadPapers({ reset: true })
})
</script>

<template>
  <div class="page practice-room">
    <section class="paper-card rise-in panel">
      <div class="head">
        <h2>AI练习室</h2>
        <p>根据主题与题型快速生成练习卷（可选仅题目或题目+答案）。</p>
      </div>
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="主题">
          <el-input v-model="form.topic" maxlength="100" placeholder="例如：Java并发、Spring事务、Redis缓存一致性" />
        </el-form-item>
        <div class="grid">
          <el-form-item label="题量">
            <el-input-number v-model="form.questionCount" :min="1" :max="50" />
          </el-form-item>
          <el-form-item label="难度">
            <el-select v-model="form.difficulty">
              <el-option v-for="item in options.difficulties" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="题型（可多选）">
          <el-checkbox-group v-model="form.questionTypes">
            <el-checkbox v-for="item in options.types" :key="item.value" :label="item.value">{{ item.label }}</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item label="试卷内容">
          <el-radio-group v-model="form.includeAnswers">
            <el-radio :value="false">仅题目</el-radio>
            <el-radio :value="true">题目+答案</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-button type="primary" :loading="state.generating" @click="generatePaper">生成试卷</el-button>
      </el-form>
    </section>

    <section class="paper-card rise-in panel">
      <div class="title-row">
        <h3>我的试卷</h3>
        <span>共 {{ state.total }} 份</span>
      </div>
      <div v-loading="state.loading" class="paper-list">
        <div v-for="paper in state.list" :key="paper.id" class="paper-item">
          <div class="meta">
            <div class="topic">{{ paper.topic }}</div>
            <div class="sub">
              <span>难度：{{ difficultyText(paper.difficulty) }}</span>
              <span>题量：{{ paper.questionCount }}</span>
              <span>题型：{{ typeListText(paper.questionTypes) }}</span>
              <span>状态：{{ paper.status }}</span>
            </div>
          </div>
          <div class="actions">
            <el-button size="small" @click="openDetail(paper.id)">预览</el-button>
            <el-button size="small" type="primary" :disabled="paper.status !== 'success'" @click="downloadPaper(paper)">下载</el-button>
          </div>
        </div>
        <div v-if="!state.loading && !state.list.length" class="empty">暂无试卷，先生成一份吧。</div>
      </div>
      <div class="load-more">
        <el-button :disabled="!state.hasMore || state.loading" @click="loadPapers">加载更多</el-button>
      </div>
    </section>

    <el-dialog v-model="state.detailVisible" title="试卷预览" width="min(92vw, 760px)" append-to-body destroy-on-close>
      <div v-loading="state.detailLoading" class="detail-box">
        <template v-if="state.detail">
          <div class="detail-meta">
            <span>主题：{{ state.detail.topic }}</span>
            <span>难度：{{ difficultyText(state.detail.difficulty) }}</span>
          </div>
          <div class="question-list">
            <div v-for="q in state.detail.questions || []" :key="`${q.no}-${q.stem}`" class="question-item">
              <div class="q-title">{{ q.no }}. [{{ typeText(q.type) }}] {{ q.stem }}</div>
              <div v-if="q.options?.length" class="q-options">
                <div v-for="op in q.options" :key="op">{{ op }}</div>
              </div>
              <div v-if="q.answer" class="q-answer">答案：{{ q.answer }}</div>
            </div>
          </div>
        </template>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped lang="scss">
.practice-room { padding-bottom: 110px; }
.panel { margin-top: 10px; padding: 16px; }
.head p { margin: 0; color: rgba(239, 231, 214, 0.65); }
.grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.title-row { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; }
.paper-list { display: grid; gap: 10px; }
.paper-item { border: 1px solid var(--line); border-radius: 12px; padding: 12px; display: flex; justify-content: space-between; gap: 12px; }
.topic { font-size: 16px; font-weight: 600; }
.sub { margin-top: 6px; display: flex; flex-wrap: wrap; gap: 12px; color: rgba(239, 231, 214, 0.65); font-size: 12px; }
.actions { display: flex; gap: 8px; align-items: center; }
.load-more { margin-top: 12px; }
.detail-box { min-height: 180px; }
.detail-meta { display: flex; gap: 16px; margin-bottom: 12px; }
.question-list { display: grid; gap: 10px; }
.question-item { border: 1px solid var(--line); border-radius: 10px; padding: 10px; }
.q-title {
  font-size: 14px;
  line-height: 1.55;
  color: rgba(239, 231, 214, 0.96);
  font-weight: 600;
}
.q-options {
  margin-top: 8px;
  padding-left: 2px;
  color: rgba(239, 231, 214, 0.82);
  font-size: 13px;
  line-height: 1.5;
}
.q-answer {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px solid rgba(239, 231, 214, 0.12);
  font-size: 13px;
  line-height: 1.5;
  font-weight: 400;
  color: rgba(196, 212, 186, 0.82);
}
.empty { color: rgba(239, 231, 214, 0.62); }
@media (max-width: 680px) {
  .grid { grid-template-columns: 1fr; }
  .paper-item { flex-direction: column; }
  .actions { justify-content: flex-end; }
}
</style>
