<template>
  <view class="core-nav-space">
    <view class="core-nav" :class="{ 'core-nav--recruitment': recruitment }" :style="{ gridTemplateColumns: `repeat(${visibleItems.length}, minmax(0, 1fr))` }" aria-label="核心功能导航">
      <button
        v-for="item in visibleItems"
        :key="item.key"
        class="core-nav-item"
        :class="{ active: item.key === active }"
        :aria-current="item.key === active ? 'page' : undefined"
        @click="open(item)"
      >
        <view class="core-nav-mark">
          <RecruitmentIcon :name="navIcons[item.key]" />
          <text v-if="item.key === 'activity' && taskCount" class="task-badge" :aria-label="`${taskCount} 项待处理`">{{ taskCount > 99 ? '99+' : taskCount }}</text>
          <text v-if="item.key === 'messages' && chat.unread" class="task-badge" :aria-label="`${chat.unread} 条未读私聊`">{{ chat.unread > 99 ? '99+' : chat.unread }}</text>
        </view>
        <text>{{ item.label }}</text>
      </button>
    </view>
    <MessageBanner />
    <UserCardPopup />
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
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
}

const props = defineProps<{ active: NavKey; student: boolean; pendingCount?: number; recruitment?: boolean }>()
const navIcons = { buddy: 'people', team: 'team', activity: 'calendar', messages: 'chat', profile: 'profile' } as const
const chat = useChatStore()
const loadedCount = ref(0)
const taskCount = computed(() => props.pendingCount ?? loadedCount.value)

const items: NavItem[] = [
  { key: 'buddy', label: '找搭子', url: '/pages/buddy/list' },
  { key: 'team', label: '组队', url: '/pages/team/list' },
  { key: 'activity', label: '我的安排', url: '/pages/activity/list' },
  { key: 'messages', label: '消息', url: '/pages/chat/list' },
  { key: 'profile', label: '我的', url: '/pages/profile/index' },
]
const visibleItems = computed(() => items.filter(item => props.student || !['buddy', 'team'].includes(item.key)))

onMounted(async () => {
  if (props.pendingCount !== undefined) return
  try {
    loadedCount.value = pendingActivityTasks(await listNotices(), props.student).length
  } catch (error) { console.error(error) }
})

function open(item: NavItem) {
  if (item.key === props.active) return
  uni.redirectTo({ url: item.url })
}
</script>

<style scoped>
.core-nav-space { flex: 0 0 calc(60px + env(safe-area-inset-bottom, 0px)); }
.core-nav {
  --recruit-icon-size: 18px;
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 20;
  display: grid;
  gap: 2px;
  width: 100%;
  padding: 5px max(4px, calc((100% - 720px) / 2)) calc(5px + env(safe-area-inset-bottom, 0px));
  box-sizing: border-box;
  border-top: 1px solid var(--rf-line, var(--ul-border, #d8e2db));
  border-radius: 0 0 12px 12px;
  background: var(--rf-surface, #fffefa);
  box-shadow: 0 -5px 18px #22392d12;
}

.core-nav-item {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
  min-height: 48px;
  margin: 0;
  padding: 2px;
  border-radius: 12px;
  color: var(--rf-muted, #516459);
  background: transparent;
  font-size: 11px;
  line-height: 1.2;
}

.core-nav-item::after { border: 0; }
.core-nav-item.active { color: var(--ul-primary, #247258); background: var(--ul-primary-soft, #dcefe4); font-weight: 600; }
.core-nav-mark { position: relative; display: flex; }
.task-badge { position: absolute; left: calc(100% - 2px); top: -5px; min-width: 13px; padding: 1px 3px; text-align: center; color: #fff; background: #a62d48; border-radius: 10px; font-size: 9px; font-variant-numeric: tabular-nums; }

.core-nav--recruitment {
  background: var(--recruit-surface);
  border-color: var(--recruit-line);
  box-shadow: 0 -4px 12px var(--recruit-shadow);
}
.core-nav--recruitment .core-nav-item { color: var(--recruit-muted); }
.core-nav--recruitment .core-nav-item.active { color: var(--recruit-accent); background: var(--recruit-soft); }

</style>
