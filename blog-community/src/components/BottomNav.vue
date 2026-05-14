<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  House,
  Star,
  Plus,
  TrendCharts,
  User,
  Reading,
} from '@element-plus/icons-vue'

import { useUserStore } from '@/stores/user'

/**
 * 底部导航（首页/关注/发布/热门/个人）
 * 游客访问策略（重要）：
 * - 游客不可访问：关注/发布/个人（点击跳转登录页）
 */

const route = useRoute()
const router = useRouter()
const user = useUserStore()

const active = computed(() => {
  if (route.path.startsWith('/article/')) return '/'
  if (route.path === '/practice-mistakes') return '/practice-room'
  return route.path
})

function go(path) {
  const needLogin = ['/following', '/publish', '/profile', '/practice-room', '/practice-mistakes', '/assistant']
  if (needLogin.includes(path) && !user.isLogin) {
    router.push({ path: '/login', query: { redirect: path } })
    return
  }
  router.push(path)
}
</script>

<template>
  <nav class="bottom" aria-label="Bottom navigation">
    <button class="tab" :class="{ on: active === '/' }" @click="go('/')" type="button">
      <el-icon><House /></el-icon>
      <span>首页</span>
    </button>

    <button class="tab" :class="{ on: active === '/following' }" @click="go('/following')" type="button">
      <el-icon><Star /></el-icon>
      <span>关注</span>
    </button>

    <button class="fab" :class="{ on: active === '/publish' }" @click="go('/publish')" type="button">
      <span class="ring" aria-hidden="true" />
      <el-icon class="plus"><Plus /></el-icon>
      <span class="sr">发布</span>
    </button>

    <button class="tab" :class="{ on: active === '/practice-room' }" @click="go('/practice-room')" type="button">
      <el-icon><Reading /></el-icon>
      <span>练习室</span>
    </button>

    <button class="tab" :class="{ on: active === '/hot' }" @click="go('/hot')" type="button">
      <el-icon><TrendCharts /></el-icon>
      <span>热门</span>
    </button>

    <button class="tab" :class="{ on: active === '/profile' }" @click="go('/profile')" type="button">
      <el-icon><User /></el-icon>
      <span>个人</span>
    </button>
  </nav>
</template>

<style scoped lang="scss">
.sr {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

.bottom {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  bottom: var(--safe-bottom);
  width: min(760px, calc(100vw - 20px));
  height: 66px;
  display: grid;
  grid-template-columns: 1fr 1fr 90px 1fr 1fr 1fr;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-radius: var(--radius-xl);
  border: 1px solid var(--line);
  background: var(--surface-glass);
  box-shadow: var(--shadow-elevated);
  backdrop-filter: blur(12px);
  z-index: 40;
}

.tab {
  appearance: none;
  border: 0;
  background: transparent;
  color: var(--text-dim);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
  height: 48px;
  border-radius: var(--radius-md);
  cursor: pointer;
  transition: transform var(--motion-fast) var(--motion-ease), background var(--motion-fast) var(--motion-ease),
    color var(--motion-fast) var(--motion-ease);

  span {
    font-family: var(--font-ui);
    font-size: 14px;
    letter-spacing: 0.6px;
  }

  :deep(.el-icon) {
    font-size: 20px;
  }

  &:hover {
    background: rgba(239, 231, 214, 0.08);
    transform: translateY(-1px);
  }

  &.on {
    color: var(--text);
    background: rgba(25, 179, 165, 0.12);
    box-shadow: inset 0 0 0 1px rgba(25, 179, 165, 0.25);
  }
}

.fab {
  position: relative;
  justify-self: center;
  width: 76px;
  height: 76px;
  margin-top: -28px;
  border-radius: var(--radius-pill);
  border: 1px solid rgba(240, 75, 58, 0.35);
  background: radial-gradient(60px 60px at 35% 30%, rgba(240, 75, 58, 0.25), transparent 60%),
    linear-gradient(180deg, rgba(240, 75, 58, 0.15), rgba(0, 0, 0, 0.2));
  box-shadow: 0 26px 70px rgba(0, 0, 0, 0.62);
  cursor: pointer;
  transition: transform var(--motion-fast) var(--motion-ease), box-shadow var(--motion-fast) var(--motion-ease);

  .ring {
    content: '';
    position: absolute;
    inset: 8px;
    border-radius: var(--radius-pill);
    border: 1px dashed rgba(239, 231, 214, 0.22);
    opacity: 0.9;
  }

  .plus {
    font-size: 28px;
    color: rgba(239, 231, 214, 0.92);
  }

  &:hover {
    transform: translateY(-2px) rotate(-1deg);
    box-shadow: 0 34px 82px rgba(0, 0, 0, 0.7);
  }

  &.on {
    border-color: rgba(240, 75, 58, 0.65);
    box-shadow: 0 34px 82px rgba(0, 0, 0, 0.7), 0 0 0 1px rgba(240, 75, 58, 0.25) inset;
  }
}

@media (max-width: 520px) {
  .bottom {
    height: 64px;
    grid-template-columns: 1fr 1fr 78px 1fr 1fr 1fr;
  }
  .fab {
    width: 70px;
    height: 70px;
    margin-top: -26px;
  }
}
</style>
