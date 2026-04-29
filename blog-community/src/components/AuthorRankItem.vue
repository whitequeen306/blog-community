<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElButton, ElTag } from 'element-plus'

const props = defineProps({
  author: { type: Object, required: true },
  rank: { type: Number, required: true },
  loading: { type: Boolean, default: false },
})

const emit = defineEmits(['follow'])
const imgOk = ref(true)
const router = useRouter()

const rankLabel = computed(() => String(props.rank).padStart(2, '0'))

function onFollow() {
  emit('follow', props.author)
}

function openProfile() {
  if (!props.author?.userId) return
  router.push(`/user/${props.author.userId}`)
}
</script>

<template>
  <div class="row">
    <div class="rank" :data-rank="rankLabel">{{ rankLabel }}</div>

    <div class="avatar clickable" @click="openProfile">
      <img v-if="imgOk" :src="author.avatar" alt="" @error="imgOk = false" />
      <div v-else class="fallback" aria-hidden="true">A</div>
    </div>

    <div class="info clickable" @click="openProfile">
      <div class="top">
        <div class="name">{{ author.nickname }}</div>
        <el-tag v-if="author.vipStatus" class="vip" size="small">VIP</el-tag>
      </div>
      <div class="intro">{{ author.intro }}</div>
      <div class="nums">
        <span>获赞 {{ author.likeCount }}</span>
        <span>粉丝 {{ author.fansCount }}</span>
      </div>
    </div>

    <el-button
      class="btn"
      size="small"
      :loading="loading"
      @click.stop="onFollow"
      :type="author.following ? 'default' : 'primary'"
    >
      {{ author.following ? '已关注' : '关注' }}
    </el-button>
  </div>
</template>

<style scoped lang="scss">
.row {
  display: grid;
  grid-template-columns: 46px 44px 1fr auto;
  align-items: center;
  gap: 12px;
  padding: 12px 12px;
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  background: var(--surface-1);
  box-shadow: var(--shadow-soft);
  transition: transform var(--motion-fast) var(--motion-ease), border-color var(--motion-fast) var(--motion-ease),
    box-shadow var(--motion-fast) var(--motion-ease);
}

.row:hover {
  transform: translateY(-2px);
  border-color: rgba(25, 179, 165, 0.3);
  box-shadow: var(--shadow-elevated);
}

.rank {
  font-family: var(--font-ui);
  letter-spacing: 1.2px;
  color: rgba(239, 231, 214, 0.7);
  text-align: center;
  padding: 9px 0;
  border-radius: var(--radius-md);
  background: linear-gradient(180deg, rgba(239, 231, 214, 0.07), rgba(0, 0, 0, 0.12));
  border: 1px solid rgba(239, 231, 214, 0.12);
}

.avatar {
  width: 44px;
  height: 44px;
  border-radius: var(--radius-md);
  overflow: hidden;
  border: 1px solid rgba(239, 231, 214, 0.14);

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    filter: saturate(0.92) contrast(1.02);
  }

  .fallback {
    width: 100%;
    height: 100%;
    display: grid;
    place-items: center;
    font-family: var(--font-ui);
    color: rgba(239, 231, 214, 0.6);
    background: rgba(0, 0, 0, 0.18);
  }
}

.clickable {
  cursor: pointer;
}

.info {
  min-width: 0;
}

.top {
  display: flex;
  align-items: center;
  gap: 10px;
}

.name {
  font-family: var(--font-title);
  letter-spacing: 0.6px;
  font-size: 18px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.intro {
  margin-top: 2px;
  color: rgba(239, 231, 214, 0.66);
  font-size: 13px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.nums {
  margin-top: 6px;
  display: flex;
  gap: 12px;
  color: rgba(239, 231, 214, 0.6);
  font-family: var(--font-ui);
  letter-spacing: 0.4px;
  font-size: 12px;
}

.btn {
  font-family: var(--font-ui);
  letter-spacing: 0.6px;
}

.vip {
  --el-tag-bg-color: rgba(242, 196, 109, 0.14);
  --el-tag-border-color: rgba(242, 196, 109, 0.32);
  --el-tag-text-color: rgba(242, 196, 109, 0.95);
  border-radius: var(--radius-pill);
}

@media (max-width: 520px) {
  .row {
    grid-template-columns: 44px 40px 1fr auto;
    gap: 10px;
  }
  .avatar {
    width: 40px;
    height: 40px;
    border-radius: 14px;
  }
}
</style>
