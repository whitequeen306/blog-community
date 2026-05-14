<script setup>
import { onMounted, reactive, ref } from 'vue'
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
  paperOptions: [],
  filterPaperId: undefined,
})

const downloadLoading = reactive({ pending: false })
const batchDeleting = ref(false)
const tableRef = ref(null)
const selectedRows = ref([])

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

async function loadPapersFilter() {
  state.papersLoading = true
  try {
    const { data } = await api.get('/practice/papers', { params: { page: 1, size: 100 } })
    if (data.code !== 0) throw new Error(data.message || '加载试卷列表失败')
    const payload = data.data || {}
    state.paperOptions = payload.list || []
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载试卷列表失败')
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

onMounted(async () => {
  await loadPapersFilter()
  await loadMistakes({ reset: true })
})
</script>

<template>
  <div class="page mistake-book">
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
          placeholder="按试卷筛选（可选）"
          clearable
          filterable
          class="mistake-filter-select"
          :loading="state.papersLoading"
          @change="onFilterChange"
        >
          <el-option
            v-for="p in state.paperOptions"
            :key="p.id"
            :label="`${p.topic || '试卷'}（#${p.id}）`"
            :value="p.id"
          />
        </el-select>
        <div class="toolbar-actions">
          <el-button
            type="danger"
            plain
            :disabled="!selectedRows.length || batchDeleting"
            :loading="batchDeleting"
            @click="batchRemove"
          >
            批量删除
          </el-button>
          <el-button type="primary" :loading="downloadLoading.pending" @click="downloadExport">导出 Markdown</el-button>
        </div>
      </div>

      <p class="row-hint">勾选多行后可批量删除；点击表格行查看完整题目与选项；导出 Markdown 始终含完整题干与选择题选项。</p>

      <div v-loading="state.loading" class="table-wrap">
        <el-empty v-if="!state.loading && !state.list.length" description="暂无错题" />
        <el-table
          v-else
          ref="tableRef"
          :data="state.list"
          stripe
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

.mistake-table {
  width: 100%;
  --el-table-border-color: var(--line);
  --el-table-bg-color: transparent;
  --el-table-tr-bg-color: rgba(12, 14, 18, 0.35);
  --el-table-header-bg-color: rgba(14, 16, 22, 0.88);
  --el-table-row-hover-bg-color: rgba(239, 231, 214, 0.05);
  --el-table-text-color: rgba(239, 231, 214, 0.88);
  --el-table-header-text-color: rgba(239, 231, 214, 0.72);
  border-radius: 10px;
  overflow: hidden;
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
.mistake-row-clickable:hover > td {
  background-color: rgba(239, 231, 214, 0.04) !important;
}
.mistake-detail-dialog .el-dialog__body {
  padding-top: 8px;
}
</style>
