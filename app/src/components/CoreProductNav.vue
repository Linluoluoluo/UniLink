<template>
  <view class="core-nav-space">
    <t-tab-bar :value="active" theme="normal" :split="false" :placeholder="true" :safe-area-inset-bottom="false" aria-label="核心功能导航" @change="change">
      <t-tab-bar-item
        v-for="item in visibleItems"
        :key="item.key"
        :value="item.key"
        :icon="item.icon"
        :badge-props="badgeOf(item.key)"
      >
        {{ item.label }}
      </t-tab-bar-item>
    </t-tab-bar>
    <MessageBanner />
    <UserCardPopup />
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import MessageBanner from '@/components/MessageBanner.vue'
import UserCardPopup from '@/components/UserCardPopup.vue'
import { useChatStore } from '@/stores/chat'
import { listNotices } from '@/api/activity'
import { pendingActivityTasks } from '@/pages/activity/notice-routing'

type NavKey = 'buddy' | 'team' | 'activity' | 'messages' | 'profile'

interface NavItem {
  key: NavKey
  label: string
  url: string
  icon: string
}

const props = defineProps<{ active: NavKey; student: boolean; pendingCount?: number; recruitment?: boolean }>()
const chat = useChatStore()
const loadedCount = ref(0)
const taskCount = computed(() => props.pendingCount ?? loadedCount.value)

/** 图标使用 TDesign 图标库（字体已本地托管）。 */
const items: NavItem[] = [
  { key: 'buddy', label: '找同伴', url: '/pages/buddy/list', icon: 'usergroup' },
  { key: 'team', label: '组队', url: '/pages/team/list', icon: 'app' },
  { key: 'activity', label: '我的安排', url: '/pages/activity/list', icon: 'calendar' },
  { key: 'messages', label: '消息', url: '/pages/chat/list', icon: 'chat' },
  { key: 'profile', label: '我的', url: '/pages/profile/index', icon: 'user' },
]
const visibleItems = computed(() => items.filter(item => props.student || !['buddy', 'team'].includes(item.key)))

function badgeOf(key: NavKey) {
  const count = key === 'activity' ? taskCount.value : key === 'messages' ? chat.unread : 0
  return count ? { count, maxCount: 99 } : {}
}

onMounted(async () => {
  if (props.pendingCount !== undefined) return
  try {
    loadedCount.value = pendingActivityTasks(await listNotices(), props.student).length
  } catch (error) { console.error(error) }
})

function change(context: { value: string | number }) {
  const item = items.find(entry => entry.key === context.value)
  if (!item || item.key === props.active) return
  uni.redirectTo({ url: item.url })
}
</script>

<style scoped>
.core-nav-space { flex: 0 0 auto; }
/* TDesign 自带的安全区计算依赖「屏幕高度 - 窗口高度」，在 WebView 壳里会算出几百像素的空白，改用标准 env()。 */
.core-nav-space :deep(.t-tab-bar) { padding-bottom: env(safe-area-inset-bottom, 0px); }
</style>
