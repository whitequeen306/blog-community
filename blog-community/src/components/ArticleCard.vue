<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'

import { ElTag } from 'element-plus'
import { View, StarFilled } from '@element-plus/icons-vue'

const props = defineProps({
  article: {
    type: Object,
    required: true,
  },
  twoColumn: {
    type: Boolean,
    default: true,
  },
})

const router = useRouter()

const publishedText = computed(() => {
  const t = Number(props.article?.publishedAt || 0)
  if (!t) return ''
  const d = new Date(t)
  const yyyy = d.getFullYear()
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const dd = String(d.getDate()).padStart(2, '0')
  return `${yyyy}-${mm}-${dd}`
})

const coverOk = computed(() => {
  const url = String(props.article?.coverUrl || '').trim()
  return !!url
})

function open() {
  router.push(`/article/${props.article.id}`)
}

function openAuthor(e) {
  e?.stopPropagation?.()
  const uid = props.article?.authorId
  if (!uid) return
  router.push(`/user/${uid}`)
}
</script>

<template>
  <article class="card paper-card rise-in" :class="{ two: twoColumn }" @click="open">
    <div class="cover">
      <img v-if="coverOk" class="img" :src="article.coverUrl" alt="" loading="lazy" decoding="async" />
      <div v-else class="fallback" aria-hidden="true">
        <span>点击查看详情</span>
      </div>

      <div class="badges">
        <el-tag v-if="article.visible === 'vip'" class="vip" size="small">VIP</el-tag>
        <el-tag v-if="article.visible === 'vip' && Number(article.price) > 0" class="vip-price" size="small">¥{{ article.price }}</el-tag>
        <el-tag v-if="article.categoryName" class="cat" size="small">{{ article.categoryName }}</el-tag>
      </div>

      <div class="sheen" aria-hidden="true" />
    </div>

    <div class="body">
      <h3 class="title">{{ article.title }}</h3>
      <p class="intro">{{ article.intro }}</p>

      <div class="meta">
        <div class="author">
          <span class="dot" aria-hidden="true" />
          <span class="name clickable-author" @click="openAuthor">{{ article.authorName }}</span>
        </div>

        <div class="stats">
          <span class="t">{{ publishedText }}</span>
          <span class="s">
            <el-icon><View /></el-icon>
            {{ article.readCount ?? '-' }}
          </span>
          <span class="s">
            <el-icon><StarFilled /></el-icon>
            {{ article.likeCount ?? '-' }}
          </span>
        </div>
      </div>
    </div>
  </article>
</template>

<style scoped lang="scss">
.card {
  cursor: pointer;
  transform: translateZ(0);
  transition: transform var(--motion-mid) var(--motion-ease), border-color var(--motion-mid) var(--motion-ease),
    box-shadow var(--motion-mid) var(--motion-ease);

  &:hover {
    transform: translateY(-5px);
    border-color: rgba(25, 179, 165, 0.38);
    box-shadow: var(--shadow-elevated), 0 0 48px rgba(25, 179, 165, 0.14), 0 0 0 1px rgba(239, 231, 214, 0.07) inset;
  }
}

.cover {
  position: relative;
  height: 168px;
  background: linear-gradient(180deg, rgba(0, 0, 0, 0.12), rgba(0, 0, 0, 0.28));
  border-bottom: 1px solid rgba(239, 231, 214, 0.14);
  overflow: hidden;

  .img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    filter: contrast(1.02) saturate(0.92);
    transform: scale(1.03);
    transition: transform 220ms ease;
  }

  .sheen {
    position: absolute;
    inset: -40% -60%;
    pointer-events: none;
    background: radial-gradient(closest-side, rgba(239, 231, 214, 0.12), transparent 60%);
    transform: rotate(16deg) translateX(-22%);
    opacity: 0;
    transition: opacity 220ms ease, transform 220ms ease;
    mix-blend-mode: screen;
  }

  .fallback {
    height: 100%;
    display: grid;
    place-items: center;
    background: radial-gradient(220px 180px at 30% 30%, rgba(25, 179, 165, 0.14), transparent 60%),
      radial-gradient(260px 200px at 70% 40%, rgba(240, 75, 58, 0.12), transparent 60%),
      rgba(0, 0, 0, 0.22);

    span {
      font-family: var(--font-ui);
      letter-spacing: 1.2px;
      color: rgba(239, 231, 214, 0.55);
    }
  }
}

.card:hover .cover .img {
  transform: scale(1.08) rotate(-0.3deg);
}

.card:hover .cover .sheen {
  opacity: 1;
  transform: rotate(16deg) translateX(6%);
}

.badges {
  position: absolute;
  left: 10px;
  top: 10px;
  display: flex;
  gap: 8px;

  :deep(.el-tag) {
    border-radius: 999px;
    padding: 0 10px;
    height: 24px;
    line-height: 22px;
    font-family: var(--font-ui);
    letter-spacing: 0.6px;
  }
}

.vip {
  --el-tag-bg-color: rgba(242, 196, 109, 0.14);
  --el-tag-border-color: rgba(242, 196, 109, 0.32);
  --el-tag-text-color: rgba(242, 196, 109, 0.95);
}

.vip-price {
  --el-tag-bg-color: rgba(240, 75, 58, 0.12);
  --el-tag-border-color: rgba(240, 75, 58, 0.32);
  --el-tag-text-color: rgba(240, 75, 58, 0.95);
}

.cat {
  --el-tag-bg-color: rgba(25, 179, 165, 0.12);
  --el-tag-border-color: rgba(25, 179, 165, 0.28);
  --el-tag-text-color: rgba(239, 231, 214, 0.9);
}

.body {
  padding: 16px 16px 18px;
}

.title {
  font-family: var(--font-title);
  font-weight: 400;
  letter-spacing: 0.08em;
  margin: 0 0 10px;
  font-size: clamp(18px, 2.4vw, 21px);
  line-height: 1.3;
  color: rgba(252, 248, 238, 0.96);
  text-shadow: 0 12px 28px rgba(0, 0, 0, 0.35);
}

.intro {
  margin: 0 0 12px;
  color: rgba(239, 231, 214, 0.68);
  font-size: 14px;
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.author {
  display: flex;
  align-items: center;
  gap: 8px;

  .dot {
    width: 8px;
    height: 8px;
    border-radius: 999px;
    background: rgba(240, 75, 58, 0.9);
    box-shadow: 0 0 0 4px rgba(240, 75, 58, 0.12);
  }
  .name {
    font-family: var(--font-ui);
    font-size: 14px;
    color: rgba(239, 231, 214, 0.82);
    letter-spacing: 0.6px;
  }
}

.clickable-author {
  cursor: pointer;
}

.stats {
  display: flex;
  align-items: center;
  gap: 10px;
  color: rgba(239, 231, 214, 0.62);
  font-size: 12px;

  .t {
    font-family: var(--font-ui);
    letter-spacing: 0.6px;
  }

  .s {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    font-family: var(--font-ui);
    letter-spacing: 0.4px;
    padding: 3px 8px;
    border-radius: var(--radius-pill);
    background: rgba(239, 231, 214, 0.06);
    border: 1px solid rgba(239, 231, 214, 0.08);
    box-shadow: 0 1px 0 rgba(255, 255, 255, 0.04) inset;
  }

  :deep(.el-icon) {
    font-size: 14px;
    opacity: 0.85;
  }
}

@media (max-width: 520px) {
  .cover {
    height: 156px;
  }
}
</style>
