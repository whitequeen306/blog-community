<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import api, { shouldSilenceError } from '@/api'
import MarkdownEditor from '@/components/MarkdownEditor.vue'
import { uploadFileToServer } from '@/utils/fileUpload'

/**
 * 发布页（需登录）
 * 表单：标题、分类、封面上传（MinIO）、Markdown 编辑器（实时预览）
 * 发布：/api/article/publish，成功后跳转首页
 */

const MAX_IMAGE_BYTES = 10 * 1024 * 1024

const router = useRouter()
const route = useRoute()

const categories = ref([])
const loadingCats = ref(false)
const submitting = ref(false)
const loadingDraft = ref(false)
const coverUploading = ref(false)

const form = reactive({
  title: '',
  categoryId: 1,
  coverUrl: '',
  content: `# 新文章\n\n写点什么，让它像一页真正的纸。\n`,
  visible: 'public',
  price: 666,
})

const editingId = computed(() => {
  const raw = route.query.editId
  const id = Array.isArray(raw) ? raw[0] : raw
  if (!id) return ''
  const normalized = String(id).trim()
  return /^\d+$/.test(normalized) ? normalized : ''
})

const isEditing = computed(() => !!editingId.value)

function beforeImageUpload(raw) {
  const okType = /^image\//.test(raw?.type || '') || /\.(jpe?g|png|webp|gif)$/i.test(raw?.name || '')
  if (!okType) {
    ElMessage.warning('请上传图片文件')
    return false
  }
  if (raw.size > MAX_IMAGE_BYTES) {
    ElMessage.warning('图片不能超过 10MB')
    return false
  }
  return true
}

async function handleCoverUpload({ file }) {
  coverUploading.value = true
  try {
    form.coverUrl = await uploadFileToServer(file, 'article-cover')
    ElMessage.success('封面上传成功')
  } catch (e) {
    if (!shouldSilenceError(e)) ElMessage.error(e?.message || '上传失败')
  } finally {
    coverUploading.value = false
  }
}

async function loadCategories() {
  loadingCats.value = true
  try {
    const { data } = await api.get('/category/list')
    if (data.code !== 0) throw new Error(data.message || '加载分类失败')
    categories.value = (data.data?.list || []).filter((c) => Number(c?.id) !== 0)
    if (categories.value.length && !categories.value.find((c) => c.id === form.categoryId)) {
      form.categoryId = categories.value[0].id
    }
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载分类失败')
    categories.value = []
  } finally {
    loadingCats.value = false
  }
}

async function submit() {
  if (!form.title.trim()) return ElMessage.error('标题不能为空')
  if (!form.categoryId) return ElMessage.error('请选择分类')
  if (!form.content.trim()) return ElMessage.error('内容不能为空')
  if (form.visible === 'vip' && (!form.price || Number(form.price) <= 0)) {
    return ElMessage.error('VIP文章价格必须大于0')
  }

  submitting.value = true
  try {
    const payload = {
      title: form.title,
      categoryId: form.categoryId,
      coverUrl: form.coverUrl,
      content: form.content,
      visible: form.visible,
      price: form.visible === 'vip' ? Number(form.price) : 0,
    }
    const { data } = isEditing.value
      ? await api.put(`/article/update/${editingId.value}`, payload)
      : await api.post('/article/publish', payload)
    if (data.code !== 0) throw new Error(data.message || '发布失败')
    ElMessage.success(isEditing.value ? '保存成功' : '发布成功')
    if (isEditing.value) {
      router.replace(`/article/${editingId.value}`)
    } else {
      router.replace('/feed')
    }
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || (isEditing.value ? '保存失败' : '发布失败'))
  } finally {
    submitting.value = false
  }
}

async function loadDraftIfNeeded() {
  if (!isEditing.value) return
  loadingDraft.value = true
  try {
    const { data } = await api.get(`/article/detail/${editingId.value}`)
    if (data.code !== 0) throw new Error(data.message || '加载文章失败')
    const article = data.data?.article
    if (!article) throw new Error('文章不存在')
    form.title = article.title || ''
    form.categoryId = article.categoryId || form.categoryId
    form.coverUrl = article.coverUrl || ''
    form.content = article.content || ''
    form.visible = article.visible || 'public'
    form.price = Number(article.price) > 0 ? Number(article.price) : 1
  } catch (e) {
    if (shouldSilenceError(e)) return
    ElMessage.error(e?.message || '加载文章失败')
    router.replace('/profile')
  } finally {
    loadingDraft.value = false
  }
}

onMounted(async () => {
  await loadCategories()
  await loadDraftIfNeeded()
})
</script>

<template>
  <div class="page publish">
    <header class="hero">
      <div class="kicker">PUBLISH</div>
      <h1 class="page-title">{{ isEditing ? '编辑你的故事' : '上版你的故事' }}</h1>
      <p class="subtle">
        {{ isEditing ? '延续内容并保存修改，保持版式不变。' : '用 Markdown 写作，实时预览排版效果，支持 VIP 单篇定价。' }}
      </p>
      <div class="hero-meta">
        <span>分类 {{ categories.length }} 个</span>
        <span>{{ form.visible === 'vip' ? `当前单篇价 ¥${form.price}` : '公开发布' }}</span>
        <span v-if="isEditing">编辑模式</span>
      </div>
    </header>

    <section v-loading="loadingDraft" class="paper-card panel rise-in">
      <el-form label-position="top">
        <div class="row">
          <el-form-item label="标题" class="grow">
            <el-input v-model="form.title" maxlength="60" placeholder="给它一个有光的名字" />
          </el-form-item>
        </div>

        <div class="row two">
          <el-form-item label="分类" class="grow">
            <el-select v-model="form.categoryId" :loading="loadingCats" placeholder="选择分类">
              <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="封面" class="grow cover-field">
            <div class="cover-upload">
              <div v-if="form.coverUrl" class="cover-preview">
                <img :src="form.coverUrl" alt="封面预览" />
                <el-button text type="danger" size="small" @click="form.coverUrl = ''">移除</el-button>
              </div>
              <div class="cover-actions">
                <el-upload
                  :show-file-list="false"
                  accept="image/jpeg,image/png,image/webp,image/gif"
                  :before-upload="beforeImageUpload"
                  :http-request="handleCoverUpload"
                >
                  <el-button :loading="coverUploading">上传封面</el-button>
                </el-upload>
                <span class="hint">保存到 MinIO；JPG/PNG/WebP/GIF，最大 10MB</span>
              </div>
            </div>
          </el-form-item>
        </div>

        <el-form-item label="可见性">
          <el-radio-group v-model="form.visible">
            <el-radio-button label="public">所有人可见</el-radio-button>
            <el-radio-button label="vip">仅 VIP 可见</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.visible === 'vip'" label="单篇购买价格">
          <el-input-number
            v-model="form.price"
            :min="1"
            :max="9999"
            controls-position="right"
            placeholder="输入价格"
          />
          <div class="hint">普通用户可按该价格购买单篇访问权限；VIP用户可直接阅读。</div>
        </el-form-item>

        <el-form-item label="正文（Markdown）">
          <MarkdownEditor v-model="form.content" />
        </el-form-item>

        <div class="actions">
          <el-button type="primary" :loading="submitting" @click="submit">{{ isEditing ? '保存修改' : '发布' }}</el-button>
          <div class="hint">{{ isEditing ? '保存后会回到文章详情页。' : '发布后会跳转回首页。' }}</div>
        </div>
      </el-form>
    </section>
  </div>
</template>

<style scoped lang="scss">
.publish {
  padding-bottom: 98px;
}

.hero {
  padding: 8px 2px 14px;
}

.kicker {
  font-family: var(--font-ui);
  letter-spacing: 2px;
  font-size: 12px;
  color: rgba(240, 75, 58, 0.95);
  display: inline-flex;
  padding: 6px 10px;
  border-radius: var(--radius-pill);
  background: rgba(240, 75, 58, 0.08);
  border: 1px solid rgba(240, 75, 58, 0.24);
}

.hero-meta {
  margin-top: 10px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;

  span {
    padding: 4px 10px;
    border-radius: var(--radius-pill);
    border: 1px solid var(--line);
    background: rgba(239, 231, 214, 0.05);
    color: var(--text-dim);
    font-size: 12px;
    font-family: var(--font-ui);
    letter-spacing: 0.6px;
  }
}

.panel {
  padding: 16px;
}

.row {
  display: grid;
  grid-template-columns: 1fr;
  gap: 12px;
}

.two {
  grid-template-columns: 1fr 1fr;
}

.actions {
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;

  :deep(.el-button) {
    font-family: var(--font-ui);
    letter-spacing: 0.8px;
  }
}

.hint {
  color: rgba(239, 231, 214, 0.6);
  font-size: 12px;
}

.cover-upload {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.cover-preview {
  display: flex;
  align-items: flex-start;
  gap: 10px;

  img {
    max-width: min(100%, 220px);
    max-height: 120px;
    border-radius: 8px;
    border: 1px solid var(--line);
    object-fit: cover;
  }
}

.cover-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;

  .hint {
    flex: 1 1 160px;
  }
}

@media (max-width: 860px) {
  .two {
    grid-template-columns: 1fr;
  }
}
</style>
