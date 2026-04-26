<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'

import BottomNav from '@/components/BottomNav.vue'
import AiAssistant from '@/components/AiAssistant.vue'

const route = useRoute()
const showBottomNav = computed(() => route.path !== '/login')
const showAssistant = computed(() => route.path !== '/login')
</script>

<template>
  <div class="app-shell">
    <div class="shell-glow left" aria-hidden="true" />
    <div class="shell-glow right" aria-hidden="true" />
    <router-view />
    <BottomNav v-if="showBottomNav" />
    <AiAssistant v-if="showAssistant" />
  </div>
</template>

<style scoped lang="scss">
.app-shell {
  min-height: 100svh;
  position: relative;
}

.shell-glow {
  position: fixed;
  pointer-events: none;
  z-index: 0;
  width: 320px;
  height: 320px;
  border-radius: 50%;
  filter: blur(40px);
  opacity: 0.22;
}

.shell-glow.left {
  left: -120px;
  top: 90px;
  background: rgba(25, 179, 165, 0.4);
}

.shell-glow.right {
  right: -120px;
  top: 160px;
  background: rgba(240, 75, 58, 0.32);
}
</style>
