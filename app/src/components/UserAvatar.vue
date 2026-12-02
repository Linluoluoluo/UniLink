<template>
  <view
    class="user-avatar"
    :class="{ 'user-avatar--tappable': tappable }"
    :aria-label="tappable ? `查看${nickname}的名片` : nickname"
    @click.stop="openCard"
  >
    <t-avatar :image="avatar || ''" :size="size + 'px'" shape="circle" :alt="nickname">{{ avatar ? '' : initial }}</t-avatar>
  </view>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useChatStore } from '@/stores/chat'

/** 用户头像：TDesign Avatar；无头像时显示昵称首字。传 userId 时点击打开名片。 */
const props = withDefaults(defineProps<{ userId?: string; nickname: string; avatar?: string | null; size?: number }>(), {
  userId: '',
  avatar: null,
  size: 40,
})

const chat = useChatStore()
const initial = computed(() => Array.from(props.nickname || '同')[0] || '同')
const tappable = computed(() => Boolean(props.userId))

function openCard() {
  if (props.userId) chat.openCard(props.userId)
}
</script>

<style scoped>
/* z-index：头像常放在 uni-app 的 button 里，button::after 覆盖层会吞掉点击，需浮在其上方。 */
.user-avatar { position: relative; z-index: 1; display: inline-flex; flex: none; line-height: 1; }
.user-avatar--tappable { cursor: pointer; }
.user-avatar :deep(.t-avatar) { color: var(--td-brand-color); background-color: var(--td-brand-color-light); font-weight: 600; }
</style>
