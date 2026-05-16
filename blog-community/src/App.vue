<script setup>
import { computed, nextTick, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'

import BottomNav from '@/components/BottomNav.vue'
import { useUserStore } from '@/stores/user'
import { showSiteFeedbackDisclaimerIfNeeded } from '@/utils/siteFeedbackDisclaimer'

const route = useRoute()
const user = useUserStore()
const showBottomNav = computed(() => route.path !== '/login' && route.path !== '/')

function scheduleSiteFeedbackDisclaimer() {
  nextTick(() => {
    showSiteFeedbackDisclaimerIfNeeded()
  })
}

onMounted(() => {
  if (user.isLogin) scheduleSiteFeedbackDisclaimer()
})

watch(
  () => user.isLogin,
  (loggedIn, wasLoggedIn) => {
    if (loggedIn && !wasLoggedIn) scheduleSiteFeedbackDisclaimer()
  },
)
</script>

<template>
  <div class="app-shell">
    <div class="shell-glow left" aria-hidden="true" />
    <div class="shell-glow right" aria-hidden="true" />
    <router-view />
    <BottomNav v-if="showBottomNav" />
  </div>
</template>

<style scoped lang="scss">
.app-shell {
  min-height: 100svh;
  position: relative;
  isolation: isolate;
}

.app-shell::before {
  content: '';
  position: fixed;
  inset: 0;
  pointer-events: none;
  z-index: 0;
  background: radial-gradient(ellipse 70% 45% at 50% 0%, rgba(25, 179, 165, 0.06), transparent 55%);
  opacity: 0.9;
}

.shell-glow {
  position: fixed;
  pointer-events: none;
  z-index: 0;
  width: min(420px, 55vw);
  height: min(420px, 55vw);
  border-radius: 50%;
  filter: blur(56px);
  opacity: 0.26;
}

.shell-glow.left {
  left: -140px;
  top: 72px;
  background: rgba(25, 179, 165, 0.42);
}

.shell-glow.right {
  right: -140px;
  top: 140px;
  background: rgba(240, 75, 58, 0.34);
}
</style>
