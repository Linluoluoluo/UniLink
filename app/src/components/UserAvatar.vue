<template>
  <view
    class="user-avatar"
    :class="{ 'user-avatar--tappable': tappable }"
    :style="{ width: size + 'px', height: size + 'px', fontSize: Math.round(size * 0.42) + 'px' }"
    :aria-label="tappable ? `查看${nickname}的名片` : nickname"
    @click.stop="openCard"
  >
    <image v-if="avatar" class="user-avatar-img" :src="avatar" mode="aspectFill" />
    <text v-else>{{ initial }}</text>
  </view>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useChatStore } from '@/stores/chat'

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
.user-avatar { position: relative; z-index: 1; display: inline-flex; flex: none; align-items: center; justify-content: center; overflow: hidden; border-radius: 50%; color: var(--ul-primary-strong, #1b624a); background: var(--ul-primary-soft, #dcefe4); font-weight: 700; line-height: 1; }
.user-avatar--tappable { cursor: pointer; }
.user-avatar-img { width: 100%; height: 100%; }
</style>
