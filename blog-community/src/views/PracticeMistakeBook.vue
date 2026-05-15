<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import api, { shouldSilenceError } from '@/api'

const state = reactive({
  loading: false,
  page: 1,
  size: 10,
  total: 0,
  hasMore: false,
  list: [],
  papersLoading: false,
  paperSummaries: [],
  filterPaperId: undefined,
})

const downloadLoading = reactive({ pending: false })
const batchDeleting = ref(false)
const batchExportLoading = ref(false)
const tableRef = ref(null)
const selectedRows = ref([])

const totalMistakesInNav = computed(() =>
  state.paperSummaries.reduce((acc, s) => acc + (Number(s.mistakeCount) || 0), 0),
)

function formatShortTime(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return String(iso).slice(0, 16)
  return d.toLocaleString()
}

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

function choiceLetter(index) {
  return String.fromCharCode(65 + Number(index))
}

function typeText(type) {
  const m = { choice: '选择题', scenario: '情景题', short: '简答题' }
  return m[type] || type || '-'
}

function onSelectionChange(rows) {
  selectedRows.value = rows || []
}

async function loadPaperSummaries() {
  state.papersLoading = true
  try {
    const { data } = await api.get('/practice/mistakes/papers')
    if (data.code !== 0) throw new Error(data.message || '加载试卷分类失败')
    state.paperSummaries = data.data || []
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载试卷分类失败')
  } finally {
    state.papersLoading = false
  }
}

async function loadMistakes({ reset = false } = {}) {
  if (state.loading) return
  state.loading = true
  try {
    const page = reset ? 1 : state.page
    const params = { page, size: state.size }
    if (state.filterPaperId != null && state.filterPaperId !== '') {
      params.paperId = state.filterPaperId
    }
    const { data } = await api.get('/practice/mistakes', { params })
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    const payload = data.data || {}
    const list = payload.list || []
    state.list = reset ? list : [...state.list, ...list]
    state.total = Number(payload.total || 0)
    state.page = Number(payload.page || page) + 1
    state.hasMore = !!payload.hasMore
    if (reset) {
      tableRef.value?.clearSelection()
      selectedRows.value = []
    }
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载失败')
  } finally {
    state.loading = false
  }
}

function onFilterChange() {
  state.page = 1
  loadMistakes({ reset: true })
}

function selectPaperFilter(paperId) {
  state.filterPaperId = paperId ?? undefined
  onFilterChange()
}

async function openMistakeDetail(row) {
  if (!row?.id) return
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    const { data } = await api.get(`/practice/mistakes/${row.id}`)
    if (data.code !== 0) throw new Error(data.message || '加载失败')
    detail.value = data.data || null
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载详情失败')
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

function closeDetail() {
  detailVisible.value = false
}

async function removeRow(row) {
  try {
    await ElMessageBox.confirm('确定从错题本移除该条记录吗？', '删除', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    const { data } = await api.delete(`/practice/mistakes/${row.id}`)
    if (data.code !== 0) throw new Error(data.message || '删除失败')
    ElMessage.success('已删除')
    if (detailVisible.value && detail.value?.id === row.id) {
      closeDetail()
    }
    await loadMistakes({ reset: true })
    await loadPaperSummaries()
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '删除失败')
  }
}

async function batchRemove() {
  const ids = selectedRows.value.map((r) => r.id).filter((id) => id != null)
  if (!ids.length) {
    ElMessage.warning('请先勾选要删除的错题')
    return
  }
  try {
    await ElMessageBox.confirm(`确定从错题本删除选中的 ${ids.length} 条记录吗？`, '批量删除', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  batchDeleting.value = true
  try {
    const { data } = await api.post('/practice/mistakes/batch-delete', { ids })
    if (data.code !== 0) throw new Error(data.message || '删除失败')
    const n = Number(data.data?.deleted ?? 0)
    ElMessage.success(n > 0 ? `已删除 ${n} 条` : '没有可删除的记录')
    const detailId = detail.value?.id
    if (detailVisible.value && detailId != null && ids.includes(detailId)) {
      closeDetail()
    }
    await loadMistakes({ reset: true })
    await loadPaperSummaries()
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '删除失败')
  } finally {
    batchDeleting.value = false
  }
}

async function downloadExport() {
  if (downloadLoading.pending) return
  downloadLoading.pending = true
  try {
    const params = {}
    if (state.filterPaperId != null && state.filterPaperId !== '') {
      params.paperId = state.filterPaperId
    }
    const { data } = await api.get('/practice/mistakes/download', { params })
    if (data.code !== 0) throw new Error(data.message || '导出失败')
    const fileId = data.data?.fileId
    if (!fileId) throw new Error('未返回文件编号')
    const fileName = data.data?.fileName || `mistake-book-${fileId}.md`
    const blobResp = await api.get(`/file/download/${fileId}`, { responseType: 'blob' })
    const url = URL.createObjectURL(blobResp.data)
    const link = document.createElement('a')
    link.href = url
    link.download = fileName
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(url)
    ElMessage.success('已开始下载（含完整题干与选择题选项）')
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '导出失败')
  } finally {
    downloadLoading.pending = false
  }
}

async function batchExportSelectedMd() {
  const ids = selectedRows.value.map((r) => r.id).filter((id) => id != null)
  if (!ids.length) {
    ElMessage.warning('请先勾选要导出的错题')
    return
  }
  if (batchExportLoading.value) return
  batchExportLoading.value = true
  try {
    const { data } = await api.post('/practice/mistakes/batch-export-md', { ids })
    if (data.code !== 0) throw new Error(data.message || '导出失败')
    const fileId = data.data?.fileId
    if (!fileId) throw new Error('未返回文件编号')
    const fileName = data.data?.fileName || `mistake-selected-${fileId}.md`
    const blobResp = await api.get(`/file/download/${fileId}`, { responseType: 'blob' })
    const url = URL.createObjectURL(blobResp.data)
    const link = document.createElement('a')
    link.href = url
    link.download = fileName
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(url)
    ElMessage.success(`已开始下载勾选 ${ids.length} 条错题的 Markdown`)
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '导出失败')
  } finally {
    batchExportLoading.value = false
  }
}

onMounted(async () => {
  await loadPaperSummaries()
  await loadMistakes({ reset: true })
})
</script>

<template>
  <div class="page mistake-book">
    <div class="mistake-layout">
      <aside class="paper-nav rise-in" v-loading="state.papersLoading">
        <div class="paper-nav-title">按试卷</div>
        <p class="paper-nav-desc">仅列出仍有错题的试卷；点击切换下方列表。</p>
        <button
          type="button"
          class="paper-nav-item"
          :class="{ active: state.filterPaperId == null || state.filterPaperId === '' }"
          @click="selectPaperFilter(null)"
        >
          <span class="paper-nav-label">全部错题</span>
          <span class="paper-nav-meta">{{ totalMistakesInNav }} 条</span>
        </button>
        <div class="paper-nav-list">
          <button
            v-for="s in state.paperSummaries"
            :key="s.paperId"
            type="button"
            class="paper-nav-item notranslate"
            translate="no"
            :class="{ active: state.filterPaperId === s.paperId }"
            @click="selectPaperFilter(s.paperId)"
          >
            <span class="paper-nav-label">{{ s.paperTopic || '（未命名试卷）' }}</span>
            <span class="paper-nav-id">#{{ s.paperId }}</span>
            <span class="paper-nav-meta">{{ s.mistakeCount }} 条 · {{ formatShortTime(s.lastMistakeTime) }}</span>
          </button>
        </div>
      </aside>

      <div class="mistake-main">
    <section class="paper-card rise-in panel">
      <div class="head head-with-link">
        <div>
          <h2>错题本</h2>
          <p>判卷后未满分题目会自动归档；同一试卷同一题号只保留最近一次记录。</p>
        </div>
        <div class="head-links">
          <router-link class="head-link" to="/practice-room">返回练习室</router-link>
          <router-link class="head-link" to="/assistant">文档助教</router-link>
        </div>
      </div>

      <div class="toolbar">
        <el-select
          v-model="state.filterPaperId"
          placeholder="快速筛选试卷（可选）"
          clearable
          filterable
          class="mistake-filter-select"
          :loading="state.papersLoading"
          @change="onFilterChange"
        >
          <el-option
            v-for="p in state.paperSummaries"
            :key="p.paperId"
            :label="`${p.paperTopic || '试卷'}（#${p.paperId}）· ${p.mistakeCount}条`"
            :value="p.paperId"
          />
        </el-select>
        <div class="toolbar-actions">
          <el-button
            class="mistake-toolbar-btn mistake-toolbar-btn--delete"
            plain
            :disabled="!selectedRows.length || batchDeleting"
            :loading="batchDeleting"
            @click="batchRemove"
          >
            批量删除
          </el-button>
          <el-button
            class="mistake-toolbar-btn mistake-toolbar-btn--export-selected"
            plain
            :disabled="!selectedRows.length || batchExportLoading"
            :loading="batchExportLoading"
            @click="batchExportSelectedMd"
          >
            导出选中 Markdown
          </el-button>
          <el-button
            class="mistake-toolbar-btn mistake-toolbar-btn--export-all"
            :loading="downloadLoading.pending"
            @click="downloadExport"
          >
            导出所有错题为Markdown文档
          </el-button>
        </div>
      </div>

      <p class="row-hint">勾选后可批量删除，或仅将勾选行导出为 Markdown；「导出所有错题为Markdown文档」会按当前试卷筛选从服务器导出**全部**错题（不限表格当前页）。</p>

      <div v-loading="state.loading" class="table-wrap">
        <el-empty v-if="!state.loading && !state.list.length" description="暂无错题" />
        <el-table
          v-else
          ref="tableRef"
          :data="state.list"
          class="mistake-table"
          row-class-name="mistake-row-clickable"
          @row-click="openMistakeDetail"
          @selection-change="onSelectionChange"
        >
          <el-table-column type="selection" width="48" />
          <el-table-column label="试卷" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">
              <div class="paper-cell">
                <span class="paper-topic notranslate" translate="no">{{ row.paperTopic || '（未命名试卷）' }}</span>
                <span class="paper-id-sub">编号 {{ row.paperId }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="questionNo" label="题号" width="72" />
          <el-table-column label="题型" width="92">
            <template #default="{ row }">{{ typeText(row.questionType) }}</template>
          </el-table-column>
          <el-table-column prop="stem" label="题目摘要" min-width="220" show-overflow-tooltip />
          <el-table-column label="得分" width="96">
            <template #default="{ row }">{{ row.score }} / {{ row.maxScore }}</template>
          </el-table-column>
          <el-table-column prop="createTime" label="记录时间" width="170" />
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button type="primary" link @click.stop="openMistakeDetail(row)">详情</el-button>
              <el-button type="danger" link @click.stop="removeRow(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="load-more">
        <el-button :disabled="!state.hasMore || state.loading" @click="loadMistakes">加载更多</el-button>
      </div>
    </section>
      </div>
    </div>

    <el-dialog
      v-model="detailVisible"
      title="错题详情"
      width="min(92vw, 640px)"
      append-to-body
      class="mistake-detail-dialog"
      @closed="detail = null"
    >
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <dl class="detail-dl">
            <dt>试卷</dt>
            <dd class="notranslate" translate="no">{{ detail.paperTopic || '（未命名）' }}（#{{ detail.paperId }}）</dd>
            <dt>题号 / 题型</dt>
            <dd>第 {{ detail.questionNo }} 题 · {{ typeText(detail.questionType) }}</dd>
            <dt>题干</dt>
            <dd class="stem-block notranslate" translate="no">{{ detail.stem || '（无）' }}</dd>
            <template v-if="detail.options?.length">
              <dt>选项</dt>
              <dd>
                <ul class="opt-list">
                  <li v-for="(op, ix) in detail.options" :key="ix" class="notranslate" translate="no">
                    <span class="opt-letter">{{ choiceLetter(ix) }}.</span>
                    <span>{{ op }}</span>
                  </li>
                </ul>
              </dd>
            </template>
            <dt>你的答案</dt>
            <dd class="notranslate" translate="no">{{ detail.userAnswer || '（空）' }}</dd>
            <dt>参考答案</dt>
            <dd class="notranslate" translate="no">{{ detail.correctAnswer || '（无）' }}</dd>
            <dt>得分</dt>
            <dd>{{ detail.score }} / {{ detail.maxScore }}</dd>
            <dt>评语</dt>
            <dd>{{ detail.feedback || '（无）' }}</dd>
            <dt>记录时间</dt>
            <dd>{{ detail.createTime }}</dd>
          </dl>
        </template>
      </div>
      <template #footer>
        <el-button @click="closeDetail">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped lang="scss">
.mistake-book {
  padding-bottom: 110px;
}
.mistake-layout {
  display: flex;
  gap: 14px;
  align-items: flex-start;
  max-width: 1120px;
  margin: 12px auto;
  padding: 0 12px;
}
.mistake-main {
  flex: 1;
  min-width: 0;
}
.mistake-main .panel {
  margin: 0;
  max-width: none;
}
.paper-nav {
  flex: 0 0 220px;
  padding: 14px 12px;
  border-radius: 12px;
  border: 1px solid var(--line);
  background: rgba(10, 12, 16, 0.72);
  position: sticky;
  top: 8px;
  max-height: calc(100vh - 96px);
  overflow: auto;
}
.paper-nav-title {
  margin: 0 0 6px;
  font-size: 15px;
  font-weight: 700;
  color: var(--text);
}
.paper-nav-desc {
  margin: 0 0 12px;
  font-size: 12px;
  line-height: 1.45;
  color: var(--text-dim);
}
.paper-nav-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.paper-nav-item {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  width: 100%;
  text-align: left;
  padding: 10px 10px;
  border-radius: 10px;
  border: 1px solid rgba(255, 255, 255, 0.08);
  background: rgba(10, 12, 16, 0.55);
  color: rgba(239, 231, 214, 0.92);
  cursor: pointer;
  font: inherit;
  transition: background 0.15s ease, border-color 0.15s ease;
}
.paper-nav-item:hover {
  background: rgba(255, 255, 255, 0.06);
  border-color: rgba(25, 179, 165, 0.35);
}
.paper-nav-item.active {
  border-color: rgba(25, 179, 165, 0.65);
  background: rgba(25, 179, 165, 0.12);
}
.paper-nav-label {
  font-weight: 600;
  font-size: 13px;
  line-height: 1.35;
}
.paper-nav-id {
  font-size: 11px;
  color: rgba(239, 231, 214, 0.55);
}
.paper-nav-meta {
  font-size: 11px;
  color: rgba(239, 231, 214, 0.62);
}
.mistake-book .panel {
  margin: 12px auto;
  max-width: 960px;
  padding: 16px;
}
.head h2 {
  margin: 0 0 8px;
  font-size: clamp(22px, 2.6vw, 28px);
  font-weight: 700;
  color: var(--text);
}
.head p {
  margin: 0;
  color: var(--text-dim);
  font-size: 14px;
  line-height: 1.55;
  max-width: 640px;
}
.head-with-link {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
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
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.toolbar-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;

  :deep(.mistake-toolbar-btn) {
    font-family: var(--font-ui);
    font-size: 14px;
    border-radius: var(--radius-sm);
    letter-spacing: 0.04em;
    transition:
      background-color var(--motion-fast) var(--motion-ease),
      border-color var(--motion-fast) var(--motion-ease),
      color var(--motion-fast) var(--motion-ease),
      box-shadow var(--motion-fast) var(--motion-ease);
  }

  :deep(.mistake-toolbar-btn--delete.el-button) {
    --el-button-text-color: var(--text);
    --el-button-bg-color: rgba(18, 12, 14, 0.55);
    --el-button-border-color: rgba(240, 75, 58, 0.45);
    --el-button-hover-text-color: var(--paper-2);
    --el-button-hover-bg-color: rgba(240, 75, 58, 0.14);
    --el-button-hover-border-color: rgba(240, 75, 58, 0.78);
    --el-button-active-bg-color: rgba(240, 75, 58, 0.22);
    --el-button-disabled-text-color: var(--text-faint);
    --el-button-disabled-bg-color: rgba(10, 12, 16, 0.35);
    --el-button-disabled-border-color: var(--line-3);
  }

  :deep(.mistake-toolbar-btn--export-selected.el-button) {
    --el-button-text-color: var(--text);
    --el-button-bg-color: rgba(10, 18, 18, 0.55);
    --el-button-border-color: rgba(25, 179, 165, 0.42);
    --el-button-hover-text-color: var(--paper);
    --el-button-hover-bg-color: rgba(25, 179, 165, 0.12);
    --el-button-hover-border-color: rgba(25, 179, 165, 0.82);
    --el-button-active-bg-color: rgba(25, 179, 165, 0.2);
    --el-button-disabled-text-color: var(--text-faint);
    --el-button-disabled-bg-color: rgba(10, 12, 16, 0.35);
    --el-button-disabled-border-color: var(--line-3);
  }

  :deep(.mistake-toolbar-btn--export-all.el-button) {
    --el-button-text-color: var(--ink);
    --el-button-bg-color: rgba(25, 179, 165, 0.82);
    --el-button-border-color: rgba(25, 179, 165, 0.35);
    --el-button-hover-text-color: var(--ink);
    --el-button-hover-bg-color: rgba(25, 179, 165, 0.95);
    --el-button-hover-border-color: rgba(239, 231, 214, 0.22);
    --el-button-active-bg-color: rgba(25, 179, 165, 1);
    box-shadow: 0 6px 18px rgba(0, 0, 0, 0.28);
  }

  :deep(.mistake-toolbar-btn--export-all.el-button:hover:not(.is-disabled)) {
    box-shadow: 0 8px 22px rgba(25, 179, 165, 0.22), 0 6px 18px rgba(0, 0, 0, 0.32);
  }
}
.mistake-filter-select {
  min-width: 220px;
  max-width: 100%;
}
.row-hint {
  margin: 0 0 12px;
  font-size: 13px;
  line-height: 1.45;
  color: var(--text-dim);
}
.table-wrap {
  min-height: 200px;
}
.load-more {
  margin-top: 12px;
}
.paper-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
  align-items: flex-start;
  padding: 8px 10px;
  border-radius: 10px;
  background: rgba(10, 12, 16, 0.45);
  border: 1px solid var(--line);
}
.paper-topic {
  font-weight: 600;
  letter-spacing: 0.01em;
  line-height: 1.4;
  color: rgba(239, 231, 214, 0.94);
}
.paper-id-sub {
  font-size: 12px;
  color: rgba(239, 231, 214, 0.55);
  font-weight: 500;
}
.detail-body {
  min-height: 120px;
}
.detail-dl {
  margin: 0;
  display: grid;
  grid-template-columns: 100px 1fr;
  gap: 10px 14px;
  font-size: 14px;
  dt {
    margin: 0;
    color: var(--text-dim);
    font-weight: 600;
  }
  dd {
    margin: 0;
    color: rgba(239, 231, 214, 0.92);
    line-height: 1.55;
  }
}
.stem-block {
  white-space: pre-wrap;
}
.opt-list {
  margin: 0;
  padding-left: 0;
  list-style: none;
  li {
    margin-bottom: 8px;
    display: flex;
    gap: 8px;
    align-items: flex-start;
    line-height: 1.5;
  }
}
.opt-letter {
  flex-shrink: 0;
  font-weight: 700;
  color: rgba(239, 231, 214, 0.75);
  min-width: 1.5em;
}

/* 全表统一深色底 + 浅色字，无斑马纹 */
.mistake-table {
  width: 100%;
  --el-table-border-color: rgba(255, 255, 255, 0.08);
  --el-table-bg-color: #0a0c0f;
  --el-table-tr-bg-color: #0a0c0f;
  --el-table-header-bg-color: #12151c;
  --el-table-row-hover-bg-color: rgba(255, 255, 255, 0.07);
  --el-table-text-color: rgba(255, 255, 255, 0.92);
  --el-table-header-text-color: rgba(255, 255, 255, 0.78);
  border-radius: 10px;
  overflow: hidden;

  :deep(.el-table__inner-wrapper::before) {
    display: none;
  }
  :deep(th.el-table__cell) {
    background-color: var(--el-table-header-bg-color) !important;
    color: var(--el-table-header-text-color);
    font-weight: 600;
  }
  :deep(td.el-table__cell) {
    background-color: var(--el-table-tr-bg-color) !important;
    color: var(--el-table-text-color);
  }
  :deep(.el-table__row:hover > td.el-table__cell) {
    background-color: var(--el-table-row-hover-bg-color) !important;
  }
  :deep(.el-checkbox__inner) {
    border-color: rgba(255, 255, 255, 0.35);
  }
}

@media (max-width: 900px) {
  .mistake-layout {
    flex-direction: column;
    align-items: stretch;
  }
  .paper-nav {
    flex: none;
    position: relative;
    top: 0;
    max-height: none;
  }
}
@media (max-width: 640px) {
  .head-with-link {
    flex-direction: column;
  }
  .head-links {
    align-items: flex-start;
  }
  .toolbar {
    flex-direction: column;
    align-items: stretch;
  }
  .toolbar-actions {
    width: 100%;
    justify-content: flex-start;
  }
  .detail-dl {
    grid-template-columns: 88px 1fr;
  }
}
</style>

<style lang="scss">
.mistake-row-clickable {
  cursor: pointer;
}
.mistake-row-clickable:hover > td.el-table__cell {
  background-color: rgba(255, 255, 255, 0.07) !important;
}
.mistake-detail-dialog .el-dialog__body {
  padding-top: 8px;
}
</style>
