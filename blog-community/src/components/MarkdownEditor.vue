<script setup>
import { computed } from 'vue'

import { marked } from 'marked'
import hljs from 'highlight.js'
import 'highlight.js/styles/github-dark.css'

/**
 * Markdown 编辑器（实时预览）
 */

const props = defineProps({
  modelValue: { type: String, default: '' },
})
const emit = defineEmits(['update:modelValue'])

// marked v9+ no longer supports a "highlight" option.
// Use a renderer override to inject highlight.js output.
const renderer = new marked.Renderer()
renderer.code = (code, infostring) => {
  const lang = (infostring || '').match(/\S*/)?.[0] || ''
  const language = lang && hljs.getLanguage(lang) ? lang : 'plaintext'
  const highlighted = hljs.highlight(code, { language }).value
  return `<pre><code class="hljs language-${language}">${highlighted}</code></pre>`
}

marked.setOptions({ gfm: true, breaks: true, renderer })

const html = computed(() => marked.parse(props.modelValue || ''))

function onInput(e) {
  emit('update:modelValue', e.target.value)
}
</script>

<template>
  <div class="editor">
    <div class="left">
      <div class="cap">编辑</div>
      <textarea class="ta" :value="modelValue" @input="onInput" placeholder="# 开始写作…" />
    </div>
    <div class="right">
      <div class="cap">预览</div>
      <div class="preview" v-html="html" />
    </div>
  </div>
</template>

<style scoped lang="scss">
.editor {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.left,
.right {
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  overflow: hidden;
  background: var(--surface-1);
}

.cap {
  height: 40px;
  display: flex;
  align-items: center;
  padding: 0 12px;
  border-bottom: 1px solid var(--line-2);
  font-family: var(--font-ui);
  letter-spacing: 0.8px;
  color: rgba(239, 231, 214, 0.74);
}

.ta {
  width: 100%;
  height: 360px;
  padding: 14px;
  box-sizing: border-box;
  resize: vertical;
  border: 0;
  outline: none;
  background: transparent;
  color: rgba(239, 231, 214, 0.88);
  font-family: var(--font-mono);
  font-size: 13px;
  line-height: 1.55;
}

.preview {
  height: 360px;
  overflow: auto;
  padding: 14px;
  box-sizing: border-box;
}

.preview :deep(h1),
.preview :deep(h2),
.preview :deep(h3) {
  font-family: var(--font-title);
  letter-spacing: 0.6px;
  font-weight: 400;
}

.preview :deep(code),
.preview :deep(pre code) {
  font-family: var(--font-mono);
}

.preview :deep(pre) {
  background: rgba(0, 0, 0, 0.28);
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  padding: 12px;
  overflow: auto;
}

@media (max-width: 860px) {
  .editor {
    grid-template-columns: 1fr;
  }
  .ta,
  .preview {
    height: 320px;
  }
}
</style>
