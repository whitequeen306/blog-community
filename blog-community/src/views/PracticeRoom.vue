<script setup>
import { computed, onMounted, onUnmounted, reactive, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import api, { shouldSilenceError } from '@/api'

const TYPE_ORDER = ['choice', 'scenario', 'short']

const form = reactive({
  topic: '',
  questionCount: 10,
  questionTypes: ['choice'],
  typeCounts: { choice: 10, scenario: 0, short: 0 },
  difficulty: 'medium',
})

const options = {
  types: [
    { label: '选择题', value: 'choice' },
    { label: '情景题', value: 'scenario' },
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
  /** 生成中示意进度 0～100（与后端实际阶段无关），成功后会短暂停在 100% */
  generateProgressPercent: 0,
  loading: false,
  page: 1,
  size: 10,
  total: 0,
  hasMore: false,
  list: [],
  /** 试卷列表页签：exam=仅题目闭卷；study=题目+参考答案研读 */
  paperListTab: 'exam',
  detailVisible: false,
  detailLoading: false,
  detail: null,
})

/** 题号字符串 -> 用户作答（选择题存选项字母 A-D） */
const userAnswers = reactive({})
const gradeBlock = reactive({ loading: false, result: null, gradedThisPreview: false })

watch(
  () => state.paperListTab,
  async (_, prev) => {
    if (prev === undefined) return
    state.page = 1
    state.list = []
    await loadPapers({ reset: true })
  },
)

/** 仅在题目 / 含参考答案 分区：由页签切换，列表接口按 includeAnswers 筛选 */
const dialogPreviewTitle = computed(() => {
  if (!state.detail) return '试卷预览'
  if (state.detail.includeAnswers) return '知识要点（含参考答案）'
  if (gradeBlock.gradedThisPreview) return '试卷预览（已判卷 · 仅查看）'
  return '试卷预览'
})

/** 已判卷（仅题目卷）：禁止改作答 */
const previewReadOnly = computed(() => gradeBlock.gradedThisPreview)

let generateProgressIntervalId = null

function bumpGenerateProgress() {
  generateProgressIntervalId = setInterval(() => {
    const p = state.generateProgressPercent
    if (p >= 92) return
    const room = 92 - p
    const step = Math.max(1, Math.min(room, room * (0.05 + Math.random() * 0.06)))
    state.generateProgressPercent = Math.min(92, Math.round((p + step) * 10) / 10)
  }, 400)
}

function stopGenerateProgressTick() {
  if (generateProgressIntervalId !== null) {
    clearInterval(generateProgressIntervalId)
    generateProgressIntervalId = null
  }
}

onUnmounted(() => {
  stopGenerateProgressTick()
})

const typeCountSum = computed(() =>
  form.questionTypes.reduce((s, t) => s + (Number(form.typeCounts[t]) || 0), 0),
)

function evenSplitTypeCounts() {
  const types = form.questionTypes
  const n = Number(form.questionCount)
  if (!types.length) return
  const sorted = TYPE_ORDER.filter((t) => types.includes(t))
  if (sorted.length === 1) {
    TYPE_ORDER.forEach((t) => {
      form.typeCounts[t] = 0
    })
    form.typeCounts[sorted[0]] = n
    return
  }
  const base = Math.floor(n / sorted.length)
  let rem = n % sorted.length
  TYPE_ORDER.forEach((t) => {
    if (!types.includes(t)) {
      form.typeCounts[t] = 0
      return
    }
    const i = sorted.indexOf(t)
    form.typeCounts[t] = base + (i < rem ? 1 : 0)
  })
}

watch(
  () => [...form.questionTypes].sort().join(','),
  () => {
    evenSplitTypeCounts()
  },
)

watch(
  () => form.questionCount,
  () => {
    if (form.questionTypes.length === 1) {
      const t = form.questionTypes[0]
      TYPE_ORDER.forEach((k) => {
        form.typeCounts[k] = k === t ? Number(form.questionCount) : 0
      })
    }
  },
)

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

function choiceLetter(index) {
  return String.fromCharCode(65 + Number(index))
}

function isChoicePicked(q, ix) {
  const u = (userAnswers[String(q.no)] || '').trim().toUpperCase()
  return u === choiceLetter(ix)
}

function findGradeDetailByQuestionNo(no) {
  const rows = gradeBlock.result?.grading?.details
  if (!Array.isArray(rows)) return null
  const n = Number(no)
  return rows.find((r) => Number(r.questionIndex) === n) ?? null
}

/** 与后端 {@link com.blog.service.impl.practice.PracticeChoiceAnswer#extractLetter(String)} 对齐 */
function extractChoiceLetterFromText(raw) {
  if (raw == null || raw === '') return ''
  const s = String(raw).trim().toUpperCase()
  const m1 = s.match(/\b([A-D])\b/)
  if (m1) return m1[1]
  const inner = s.match(/[（(]\s*([A-D])\s*[）)]/)
  if (inner) return inner[1]
  const m2 = s.match(/[ABCD]/)
  return m2 ? m2[0] : ''
}

/** 已判卷选择题：优先卷面标答，否则机判明细中的参考答案 */
function correctLetterForGradedChoice(q) {
  if (!q) return ''
  let t = extractChoiceLetterFromText(q.answer)
  if (t) return t
  const d = findGradeDetailByQuestionNo(q.no)
  return extractChoiceLetterFromText(d?.correctAnswer)
}

function choiceReadonlyRowClass(q, ix) {
  if (!gradeBlock.gradedThisPreview || q.type !== 'choice') {
    return {}
  }
  const L = choiceLetter(ix)
  const user = (userAnswers[String(q.no)] || '').trim().toUpperCase()
  const correct = correctLetterForGradedChoice(q)
  if (!correct) {
    return { 'choice-readonly-row--picked': isChoicePicked(q, ix) }
  }
  if (user && user === correct) {
    return L === user ? { 'choice-readonly-row--correct-user': true } : {}
  }
  if (user && user !== correct) {
    const c = {}
    if (L === user) c['choice-readonly-row--wrong-user'] = true
    if (L === correct) c['choice-readonly-row--correct-reveal'] = true
    return c
  }
  return { 'choice-readonly-row--picked': isChoicePicked(q, ix) }
}

function choiceShowWrongPickTag(q, ix) {
  if (!gradeBlock.gradedThisPreview || q.type !== 'choice') return false
  const L = choiceLetter(ix)
  const user = (userAnswers[String(q.no)] || '').trim().toUpperCase()
  const correct = correctLetterForGradedChoice(q)
  return !!(user && correct && user !== correct && L === user)
}

function choiceShowCorrectRevealTag(q, ix) {
  if (!gradeBlock.gradedThisPreview || q.type !== 'choice') return false
  const L = choiceLetter(ix)
  const user = (userAnswers[String(q.no)] || '').trim().toUpperCase()
  const correct = correctLetterForGradedChoice(q)
  return !!(user && correct && user !== correct && L === correct)
}

function hydrateDetailFromServer() {
  gradeBlock.result = null
  gradeBlock.gradedThisPreview = false
  Object.keys(userAnswers).forEach((k) => delete userAnswers[k])
  const qs = state.detail?.questions || []
  for (const q of qs) {
    userAnswers[String(q.no)] = ''
  }
  const d = state.detail
  if (!d) return
  if (d.lastUserAnswers && typeof d.lastUserAnswers === 'object') {
    for (const [k, v] of Object.entries(d.lastUserAnswers)) {
      if (Object.prototype.hasOwnProperty.call(userAnswers, k)) {
        userAnswers[k] = v != null ? String(v) : ''
      }
    }
  }
  if (d.graded && d.lastGrade) {
    gradeBlock.result = d.lastGrade
    gradeBlock.gradedThisPreview = true
  }
}

function extractApiErrorMessage(e, fallback) {
  const fromBody = e?.response?.data?.message
  if (fromBody && typeof fromBody === 'string') return fromBody
  return e?.message || fallback
}

async function loadPapers({ reset = false } = {}) {
  if (state.loading) return
  state.loading = true
  try {
    const page = reset ? 1 : state.page
    const includeAnswers = state.paperListTab === 'study'
    const { data } = await api.get('/practice/papers', {
      params: { page, size: state.size, includeAnswers },
    })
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

async function generatePaper(includeAnswers) {
  if (!form.topic.trim()) {
    ElMessage.warning('请输入主题')
    return
  }
  if (!form.questionTypes.length) {
    ElMessage.warning('至少选择一种题型')
    return
  }
  if (form.questionTypes.length > 1) {
    if (typeCountSum.value !== Number(form.questionCount)) {
      ElMessage.warning('各题型数量之和须等于总题数')
      return
    }
  }
  let generateOk = false
  state.generating = true
  state.generateProgressPercent = 0
  bumpGenerateProgress()
  try {
    const payload = {
      topic: form.topic.trim(),
      questionCount: Number(form.questionCount),
      questionTypes: form.questionTypes,
      difficulty: form.difficulty,
      includeAnswers: Boolean(includeAnswers),
    }
    if (form.questionTypes.length > 1) {
      const tc = {}
      form.questionTypes.forEach((t) => {
        tc[t] = Number(form.typeCounts[t]) || 0
      })
      payload.typeCounts = tc
    }
    const { data } = await api.post('/practice/papers/generate', payload, { timeout: 300_000 })
    if (data.code !== 0) throw new Error(data.message || '生成失败')
    stopGenerateProgressTick()
    state.generateProgressPercent = 100
    generateOk = true
    ElMessage.success('试卷生成成功')
    const prevTab = state.paperListTab
    state.paperListTab = includeAnswers ? 'study' : 'exam'
    if (prevTab === state.paperListTab) {
      await loadPapers({ reset: true })
    }
    setTimeout(() => {
      state.generateProgressPercent = 0
    }, 550)
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '生成失败')
  } finally {
    stopGenerateProgressTick()
    state.generating = false
    if (!generateOk) {
      state.generateProgressPercent = 0
    }
  }
}

async function openDetail(id) {
  state.detailVisible = true
  state.detailLoading = true
  try {
    const { data } = await api.get(`/practice/papers/${id}`)
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    state.detail = data.data || null
    hydrateDetailFromServer()
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(extractApiErrorMessage(e, '加载失败'))
    state.detailVisible = false
  } finally {
    state.detailLoading = false
  }
}

function closePreview() {
  state.detailVisible = false
}

async function submitGrade() {
  if (!state.detail?.id) return
  if (gradeBlock.gradedThisPreview || gradeBlock.loading) return
  if (state.detail.includeAnswers) {
    ElMessage.warning('「题目+参考答案」为研读模式，不支持判卷')
    return
  }
  if (state.detail.status !== 'success') {
    ElMessage.warning('仅生成成功的试卷可判卷')
    return
  }
  const qa = {}
  for (const q of state.detail.questions || []) {
    const k = String(q.no)
    qa[k] = userAnswers[k] ?? ''
  }
  if (!Object.keys(qa).length) {
    ElMessage.warning('没有可提交的试题')
    return
  }
  gradeBlock.loading = true
  try {
    const { data } = await api.post(
      '/practice/grade',
      { paperId: state.detail.id, userAnswers: qa },
      { timeout: 300_000 },
    )
    if (data.code !== 0) throw new Error(data.message || '判卷失败')
    gradeBlock.result = data.data || null
    gradeBlock.gradedThisPreview = true
    const pid = state.detail?.id
    if (pid != null) {
      const row = state.list.find((x) => x.id === pid)
      if (row) row.graded = true
      if (state.detail) {
        state.detail.graded = true
        state.detail.lastGrade = data.data
      }
    }
    const n = gradeBlock.result?.mistakesPersisted ?? 0
    ElMessage.success(`判卷完成，已归档 ${n} 条错题`)
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(extractApiErrorMessage(e, '判卷失败'))
  } finally {
    gradeBlock.loading = false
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

async function deletePaper(item) {
  try {
    await ElMessageBox.confirm(`确定删除「${item.topic || '该试卷'}」吗？将同时移除云端文件。`, '删除试卷', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    const { data } = await api.delete(`/practice/papers/${item.id}`)
    if (data.code !== 0) throw new Error(data.message || '删除失败')
    ElMessage.success('已删除')
    if (state.detail?.id === item.id) {
      state.detailVisible = false
      state.detail = null
    }
    await loadPapers({ reset: true })
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '删除失败')
  }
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
      <div class="head head-with-link">
        <div>
          <h2>AI练习室</h2>
          <p>
            由大模型按主题与题型直接出题（不依赖知识库检索）。「我的试卷」下用页签切换：仅题目（闭卷作答与判卷）与题目+参考答案（研读）各自独立列表；生成成功后会自动切到对应页签。
          </p>
        </div>
        <div class="head-links">
          <router-link class="head-link" to="/practice-mistakes">错题本</router-link>
          <router-link class="head-link" to="/assistant">文档助教（RAG）</router-link>
        </div>
      </div>
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="主题">
          <el-input
            v-model="form.topic"
            maxlength="100"
            placeholder="例如：Java并发、Spring事务、Redis缓存一致性"
            class="notranslate"
            translate="no"
          />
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
        <el-form-item v-if="form.questionTypes.length > 1" label="各题型数量（须相加等于总题数）">
          <div class="type-counts">
            <div v-for="t in TYPE_ORDER.filter((x) => form.questionTypes.includes(x))" :key="t" class="type-count-row">
              <span class="type-count-label">{{ typeText(t) }}</span>
              <el-input-number
                v-model="form.typeCounts[t]"
                :min="0"
                :max="Number(form.questionCount)"
                size="small"
              />
            </div>
            <p class="type-count-hint" :class="{ ok: typeCountSum === Number(form.questionCount) }">
              已分配 {{ typeCountSum }} / 总题数 {{ form.questionCount }}
            </p>
          </div>
        </el-form-item>
        <div class="generate-split">
          <div class="mode-card mode-card--exam">
            <div class="mode-card-head">
              <h4>闭卷自测</h4>
              <p class="mode-desc">仅题目；可作答、判卷并写入错题本。</p>
            </div>
            <el-button
              type="primary"
              :loading="state.generating"
              :disabled="state.generating"
              @click="generatePaper(false)"
            >
              生成闭卷卷
            </el-button>
          </div>
          <div class="mode-card mode-card--study">
            <div class="mode-card-head">
              <h4>知识点研读</h4>
              <p class="mode-desc">题目 + 参考答案；适合当讲义阅读，不提供闭卷判卷。</p>
            </div>
            <el-button :loading="state.generating" :disabled="state.generating" @click="generatePaper(true)">
              生成研读卷
            </el-button>
          </div>
        </div>
        <div v-if="state.generating || state.generateProgressPercent > 0" class="generate-progress-wrap">
          <el-progress
            :percentage="Math.min(100, Math.round(Number(state.generateProgressPercent)))"
            :stroke-width="10"
            striped
            striped-flow
            :duration="12"
          />
        </div>
      </el-form>
    </section>

    <section class="paper-card rise-in panel">
      <div class="title-row title-row--tabs">
        <h3>我的试卷</h3>
        <el-radio-group v-model="state.paperListTab" class="paper-list-tabs">
          <el-radio-button value="exam">仅题目</el-radio-button>
          <el-radio-button value="study">题目 + 参考答案</el-radio-button>
        </el-radio-group>
        <span class="paper-total">本页签共 {{ state.total }} 份</span>
      </div>
      <p class="paper-tab-hint">
        <template v-if="state.paperListTab === 'exam'">闭卷卷：可预览作答、提交判卷并写入错题本。</template>
        <template v-else>研读卷：含开放题参考答案，适合当讲义阅读，不提供闭卷判卷。</template>
      </p>
      <div v-loading="state.loading" class="paper-list">
        <div v-if="state.list.length" class="paper-section paper-section--flat">
          <div v-for="paper in state.list" :key="paper.id" class="paper-item">
            <div class="meta">
              <div class="topic-line">
                <span class="topic notranslate" translate="no">{{ paper.topic }}</span>
                <span v-if="paper.graded" class="graded-pill">已判卷</span>
              </div>
              <div class="sub">
                <span>{{ paper.includeAnswers ? '卷面：含参考答案' : '卷面：仅题目' }}</span>
                <span>难度：{{ difficultyText(paper.difficulty) }}</span>
                <span>题量：{{ paper.questionCount }}</span>
                <span>题型：{{ typeListText(paper.questionTypes) }}</span>
                <span>状态：{{ paper.status }}</span>
              </div>
            </div>
            <div class="actions">
              <el-button size="small" @click="openDetail(paper.id)">{{
                paper.includeAnswers ? '预览' : paper.graded ? '查看记录' : '预览'
              }}</el-button>
              <el-button size="small" type="primary" :disabled="paper.status !== 'success'" @click="downloadPaper(paper)">下载</el-button>
              <el-button size="small" type="danger" plain @click="deletePaper(paper)">删除</el-button>
            </div>
          </div>
        </div>

        <div v-if="!state.loading && !state.list.length" class="empty">
          {{ state.paperListTab === 'exam' ? '暂无「仅题目」试卷，可用上方「生成闭卷卷」创建。' : '暂无「题目+参考答案」试卷，可用上方「生成研读卷」创建。' }}
        </div>
      </div>
      <div class="load-more">
        <el-button :disabled="!state.hasMore || state.loading" @click="loadPapers">加载更多</el-button>
      </div>
    </section>

    <el-dialog
      v-model="state.detailVisible"
      :title="dialogPreviewTitle"
      width="min(92vw, 760px)"
      append-to-body
      destroy-on-close
    >
      <div v-loading="state.detailLoading" class="detail-box">
        <template v-if="state.detail">
          <div class="detail-meta">
            <span>主题：<span class="notranslate" translate="no">{{ state.detail.topic }}</span></span>
            <span>难度：{{ difficultyText(state.detail.difficulty) }}</span>
            <span>状态：{{ state.detail.status }}</span>
            <span v-if="state.detail.includeAnswers">卷面：含参考答案</span>
            <span v-else>卷面：仅题目</span>
            <span v-if="state.detail.includeAnswers" class="study-mode-hint">研读模式 · 无作答与判卷</span>
          </div>
          <div class="question-list">
            <div v-for="q in state.detail.questions || []" :key="`${q.no}-${q.stem}`" class="question-item">
              <div class="q-title">{{ q.no }}. [{{ typeText(q.type) }}] {{ q.stem }}</div>
              <div v-if="q.options?.length" class="q-options">
                <div v-for="op in q.options" :key="op">{{ op }}</div>
              </div>
              <div v-if="q.answer" class="q-answer">答案：{{ q.answer }}</div>
              <div v-if="state.detail.status === 'success' && !state.detail.includeAnswers" class="answer-entry">
                <div class="answer-label">{{ previewReadOnly ? '我的作答（已提交）' : '我的作答' }}</div>
                <div v-if="q.type === 'choice' && q.options?.length" class="choice-answer-wrap">
                  <div v-if="previewReadOnly" class="choice-readonly-list">
                    <div
                      v-for="(_op, ix) in q.options"
                      :key="ix"
                      class="choice-readonly-row"
                      :class="choiceReadonlyRowClass(q, ix)"
                    >
                      <span class="choice-readonly-letter">{{ choiceLetter(ix) }}</span>
                      <span class="choice-readonly-text">{{ _op }}</span>
                      <el-tag
                        v-if="choiceShowWrongPickTag(q, ix)"
                        type="danger"
                        effect="dark"
                        size="small"
                        class="picked-tag"
                        >你选择的</el-tag
                      >
                      <el-tag
                        v-if="choiceShowCorrectRevealTag(q, ix)"
                        type="success"
                        effect="dark"
                        size="small"
                        class="picked-tag"
                        >参考答案</el-tag
                      >
                    </div>
                  </div>
                  <el-radio-group
                    v-else
                    v-model="userAnswers[String(q.no)]"
                    class="choice-answers"
                  >
                    <el-radio
                      v-for="(_op, ix) in q.options || []"
                      :key="ix"
                      :label="choiceLetter(ix)"
                      class="choice-radio"
                    >
                      {{ (q.options || [])[ix] }}
                    </el-radio>
                  </el-radio-group>
                </div>
                <el-input
                  v-else
                  v-model="userAnswers[String(q.no)]"
                  type="textarea"
                  :rows="3"
                  maxlength="8000"
                  show-word-limit
                  placeholder="请在此作答"
                  class="notranslate"
                  translate="no"
                  :readonly="previewReadOnly"
                  :class="{ 'text-answer--readonly': previewReadOnly }"
                />
              </div>
            </div>
          </div>

          <div v-if="state.detail.status === 'success' && state.detail.includeAnswers" class="grade-actions study-sheet-actions">
            <el-button @click="closePreview">返回练习室</el-button>
          </div>
          <div v-else-if="state.detail.status === 'success'" class="grade-actions">
            <el-button @click="closePreview">返回练习室</el-button>
            <div class="grade-actions-end">
              <span v-if="gradeBlock.gradedThisPreview" class="graded-hint">已判卷</span>
              <el-button
                v-if="!gradeBlock.gradedThisPreview"
                type="primary"
                :loading="gradeBlock.loading"
                :disabled="gradeBlock.loading"
                @click="submitGrade"
              >
                提交判卷
              </el-button>
            </div>
          </div>

          <div v-if="gradeBlock.result?.grading && !state.detail.includeAnswers" class="grade-result">
            <div class="grade-head">
              <span class="score-pill">
                得分 {{ gradeBlock.result.grading.totalScore }} / {{ gradeBlock.result.grading.maxScore }}
              </span>
              <span class="muted" v-if="gradeBlock.result.mistakesPersisted != null">
                已写入错题本 {{ gradeBlock.result.mistakesPersisted }} 条
              </span>
            </div>
            <div v-if="gradeBlock.result.grading.summary" class="grade-summary notranslate" translate="no">
              {{ gradeBlock.result.grading.summary }}
            </div>
            <el-table :data="gradeBlock.result.grading.details || []" stripe size="small" class="grade-table">
              <el-table-column prop="questionIndex" label="#" width="48" />
              <el-table-column label="题型" width="82">
                <template #default="{ row }">{{ typeText(row.type) }}</template>
              </el-table-column>
              <el-table-column prop="questionText" label="题干" min-width="160" show-overflow-tooltip />
              <el-table-column prop="userAnswer" label="你的答案" width="110" show-overflow-tooltip />
              <el-table-column prop="correctAnswer" label="参考答案" width="110" show-overflow-tooltip />
              <el-table-column label="得分" width="88">
                <template #default="{ row }">{{ row.score }} / {{ row.maxScore }}</template>
              </el-table-column>
              <el-table-column prop="feedback" label="评语" min-width="140" show-overflow-tooltip />
            </el-table>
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
.head-with-link {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}
.head-links {
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
}
.head-link {
  font-size: 14px;
  color: rgba(25, 179, 165, 0.95);
  text-decoration: none;
  white-space: nowrap;
}
.head-link:hover {
  text-decoration: underline;
}
.generate-split {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  margin-top: 4px;
}
.mode-card {
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 120px;
  background: rgba(15, 18, 22, 0.35);
}
.mode-card--study {
  border-color: rgba(242, 196, 109, 0.22);
}
.mode-card-head h4 {
  margin: 0 0 6px;
  font-size: 15px;
  font-weight: 600;
  color: var(--text);
}
.mode-desc {
  margin: 0;
  font-size: 12px;
  line-height: 1.45;
  color: var(--text-dim);
}
.generate-progress-wrap {
  margin-top: 14px;
}
.grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.title-row { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; }
.title-row--tabs {
  flex-wrap: wrap;
  gap: 10px 14px;
  align-items: center;
}
.title-row--tabs h3 {
  margin: 0;
}
.paper-list-tabs {
  flex: 1 1 auto;
  display: flex;
  justify-content: flex-end;
  min-width: 0;
}
.paper-list-tabs :deep(.el-radio-button__inner) {
  background: rgba(12, 14, 18, 0.55);
  border-color: var(--line);
  color: var(--text-dim);
  box-shadow: none !important;
}
.paper-list-tabs :deep(.el-radio-button__original-radio:checked + .el-radio-button__inner) {
  background: rgba(239, 231, 214, 0.1);
  border-color: rgba(239, 231, 214, 0.35);
  color: rgba(239, 231, 214, 0.95);
  box-shadow: none !important;
}
.paper-list-tabs :deep(.el-radio-button:first-child .el-radio-button__inner) {
  border-left-color: var(--line);
}
.paper-list-tabs :deep(.el-radio-button__original-radio:checked + .el-radio-button__inner:hover) {
  background: rgba(239, 231, 214, 0.14);
}
.paper-total {
  width: 100%;
  font-size: 13px;
  color: rgba(239, 231, 214, 0.62);
}
@media (min-width: 720px) {
  .title-row--tabs .paper-total {
    width: auto;
    margin-left: auto;
  }
}
.paper-tab-hint {
  margin: -4px 0 14px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-dim);
}
.paper-list { display: grid; gap: 20px; }
.paper-section {
  display: grid;
  gap: 10px;
}
.paper-section--flat {
  gap: 12px;
}
.paper-section-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--text);
  letter-spacing: 0.02em;
}
.paper-section-hint {
  margin: 0;
  font-size: 12px;
  line-height: 1.45;
  color: var(--text-dim);
}
.topic-line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}
.graded-pill {
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid rgba(25, 179, 165, 0.35);
  color: rgba(196, 230, 226, 0.95);
  background: rgba(25, 179, 165, 0.12);
}
.paper-item { border: 1px solid var(--line); border-radius: 12px; padding: 12px; display: flex; justify-content: space-between; gap: 12px; }
.topic { font-size: 16px; font-weight: 600; }
.sub { margin-top: 6px; display: flex; flex-wrap: wrap; gap: 12px; color: rgba(239, 231, 214, 0.65); font-size: 12px; }
.actions { display: flex; gap: 8px; align-items: center; }
.load-more { margin-top: 12px; }
.type-counts { display: flex; flex-direction: column; gap: 10px; }
.type-count-row { display: flex; align-items: center; gap: 12px; }
.type-count-label { min-width: 72px; color: rgba(239, 231, 214, 0.85); font-size: 14px; }
.type-count-hint { margin: 0; font-size: 13px; color: rgba(255, 180, 120, 0.95); }
.type-count-hint.ok { color: rgba(196, 212, 186, 0.9); }
.detail-box { min-height: 180px; }
.detail-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 16px; margin-bottom: 12px; }
.study-mode-hint {
  font-size: 12px;
  color: rgba(242, 196, 109, 0.88);
}
.study-sheet-actions {
  justify-content: flex-start;
}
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
.answer-entry {
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed rgba(239, 231, 214, 0.18);
}
.answer-label {
  font-size: 12px;
  color: rgba(239, 231, 214, 0.62);
  margin-bottom: 8px;
}
.choice-answers {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
}
.choice-radio {
  margin-right: 0;
}
.choice-answer-wrap {
  width: 100%;
}
.choice-readonly-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.choice-readonly-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid rgba(239, 231, 214, 0.12);
  background: rgba(10, 12, 16, 0.45);
  font-size: 13px;
  line-height: 1.45;
  color: rgba(239, 231, 214, 0.78);
}
.choice-readonly-row--picked {
  border-width: 2px;
  border-color: rgba(25, 179, 165, 0.85);
  background: linear-gradient(90deg, rgba(25, 179, 165, 0.22), rgba(25, 179, 165, 0.06));
  box-shadow: 0 0 0 1px rgba(25, 179, 165, 0.25);
}
.choice-readonly-row--correct-user {
  border-width: 2px;
  border-color: rgba(72, 199, 116, 0.9);
  background: linear-gradient(90deg, rgba(72, 199, 116, 0.28), rgba(72, 199, 116, 0.08));
  box-shadow: 0 0 0 1px rgba(72, 199, 116, 0.3);
}
.choice-readonly-row--correct-user .choice-readonly-letter,
.choice-readonly-row--correct-user .choice-readonly-text {
  color: rgba(198, 240, 210, 0.95);
}
.choice-readonly-row--wrong-user {
  border-width: 2px;
  border-color: rgba(230, 90, 90, 0.92);
  background: linear-gradient(90deg, rgba(230, 90, 90, 0.22), rgba(230, 90, 90, 0.06));
  box-shadow: 0 0 0 1px rgba(230, 90, 90, 0.28);
}
.choice-readonly-row--wrong-user .choice-readonly-letter,
.choice-readonly-row--wrong-user .choice-readonly-text {
  color: rgba(255, 210, 210, 0.95);
}
.choice-readonly-row--correct-reveal {
  border-width: 2px;
  border-color: rgba(72, 199, 116, 0.9);
  background: linear-gradient(90deg, rgba(72, 199, 116, 0.22), rgba(72, 199, 116, 0.07));
  box-shadow: 0 0 0 1px rgba(72, 199, 116, 0.28);
}
.choice-readonly-row--correct-reveal .choice-readonly-letter,
.choice-readonly-row--correct-reveal .choice-readonly-text {
  color: rgba(198, 240, 210, 0.95);
}
.choice-readonly-letter {
  flex-shrink: 0;
  width: 22px;
  font-weight: 700;
  color: rgba(239, 231, 214, 0.95);
}
.choice-readonly-text {
  flex: 1;
  min-width: 0;
}
.picked-tag {
  flex-shrink: 0;
  margin-left: auto;
}
.text-answer--readonly :deep(.el-textarea__inner) {
  border-color: rgba(25, 179, 165, 0.35);
  background: rgba(25, 179, 165, 0.08);
}
.grade-actions {
  margin-top: 14px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.grade-actions-end {
  display: flex;
  align-items: center;
  gap: 12px;
}
.graded-hint {
  font-size: 14px;
  color: rgba(196, 212, 186, 0.88);
}
.grade-result {
  margin-top: 18px;
  padding-top: 12px;
  border-top: 1px solid rgba(239, 231, 214, 0.14);
}
.grade-head {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 10px;
}
.score-pill {
  font-weight: 600;
  padding: 4px 10px;
  border-radius: 999px;
  background: rgba(25, 179, 165, 0.15);
  color: rgba(196, 230, 226, 0.95);
  font-size: 14px;
}
.muted {
  font-size: 13px;
  color: rgba(239, 231, 214, 0.55);
}
.grade-summary {
  font-size: 14px;
  line-height: 1.6;
  color: rgba(239, 231, 214, 0.88);
  margin-bottom: 12px;
}
.grade-table {
  width: 100%;
}
.empty { color: rgba(239, 231, 214, 0.62); }
@media (max-width: 680px) {
  .grid { grid-template-columns: 1fr; }
  .paper-item { flex-direction: column; }
  .actions { justify-content: flex-end; }
  .generate-split { grid-template-columns: 1fr; }
}
</style>
