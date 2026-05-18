import { marked } from 'marked'

const renderer = new marked.Renderer()
renderer.code = (code, infostring) => {
  const lang = (infostring || '').match(/\S*/)?.[0] || ''
  const escaped = code
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
  const langClass = lang ? ` class="language-${lang}"` : ''
  return `<pre><code${langClass}>${escaped}</code></pre>`
}

marked.setOptions({ gfm: true, breaks: true, renderer })

/** 剥离常见 XSS 载体（LLM 输出不可信） */
function sanitizeAssistantHtml(html) {
  if (!html) return ''
  return html
    .replace(/<script\b[^<]*(?:(?!<\/script>)<[^<]*)*<\/script>/gi, '')
    .replace(/<iframe\b[^<]*(?:(?!<\/iframe>)<[^<]*)*<\/iframe>/gi, '')
    .replace(/\son\w+\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)/gi, '')
    .replace(/javascript:/gi, '')
}

/** 助教回复 Markdown → HTML（对话区渲染用） */
export function renderAssistantMarkdown(text) {
  const raw = text == null ? '' : String(text)
  if (!raw.trim()) return ''
  return sanitizeAssistantHtml(marked.parse(raw))
}
