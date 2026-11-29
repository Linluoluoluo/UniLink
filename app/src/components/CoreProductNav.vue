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
        <RecruitmentIcon v-if="recruitment" :name="recruitmentIcons[item.key]" />
        <text v-else class="core-nav-icon" aria-hidden="true">{{ item.icon }}</text>
        <text>{{ item.label }}</text>
        <text v-if="item.key === 'activity' && taskCount" class="task-badge" :aria-label="`${taskCount} 项待处理`">{{ taskCount > 99 ? '99+' : taskCount }}</text>
      </button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { listNotices } from '@/api/activity'
import { pendingActivityTasks } from '@/pages/activity/notice-routing'

type NavKey = 'buddy' | 'team' | 'reunion' | 'activity' | 'messages' | 'profile'

interface NavItem {
  key: NavKey
  label: string
  icon: string
  url: string
}

const props = defineProps<{ active: NavKey; student: boolean; pendingCount?: number; recruitment?: boolean }>()
const recruitmentIcons = { buddy: 'people', team: 'team', reunion: 'campus', activity: 'calendar', messages: 'chat', profile: 'profile' } as const
const loadedCount = ref(0)
const taskCount = computed(() => props.pendingCount ?? loadedCount.value)

const items: NavItem[] = [
  { key: 'buddy', label: '找搭子', icon: '◎', url: '/pages/buddy/list' },
  { key: 'team', label: '组队', icon: '◇', url: '/pages/team/list' },
  { key: 'reunion', label: '回校局', icon: '⌂', url: '/pages/reunion/list' },
  { key: 'activity', label: '我的安排', icon: '◷', url: '/pages/activity/list' },
  { key: 'messages', label: '消息', icon: '◌', url: '/pages/chat/list' },
  { key: 'profile', label: '我的', icon: '♙', url: '/pages/profile/index' },
]
const visibleItems = computed(() => items.filter(item => props.student ? item.key !== 'reunion' : !['buddy', 'team'].includes(item.key)))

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
  position: fixed;
  left: 0;
  right: 0;
  bottom: max(5px, env(safe-area-inset-bottom, 0px));
  z-index: 20;
  display: grid;
  gap: 4px;
  width: calc(100% - 24px);
  max-width: 620px;
  margin: 0 auto;
  padding: 5px;
  box-sizing: border-box;
  border: 1px solid rgba(216, 226, 219, 0.88);
  border-radius: 0 0 17px 17px;
  background: rgba(255, 255, 255, 0.9);
  box-shadow: 0 -6px 22px rgba(30, 67, 51, 0.09);
  backdrop-filter: blur(16px);
}

.core-nav-item {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-width: 0;
  min-height: 42px;
  margin: 0;
  padding: 0 10px;
  border-radius: 12px;
  color: #748078;
  background: transparent;
  font-size: 12px;
  line-height: 1.2;
}

.core-nav-item::after { border: 0; }
.core-nav-item.active { color: var(--ul-primary, #247258); background: var(--ul-primary-soft, #dcefe4); font-weight: 600; }
.core-nav-icon { font-size: 15px; }
.task-badge { position: absolute; right: 3px; top: 2px; min-width: 13px; padding: 1px 3px; text-align: center; color: #fff; background: #b6384d; border-radius: 10px; font-size: 9px; }

.core-nav--recruitment {
  --recruit-icon-size: 16px;
  width: calc(100% - 32px);
  max-width: 780px;
  background: var(--recruit-surface);
  border-color: var(--recruit-line);
  box-shadow: 0 -4px 12px var(--recruit-shadow);
}
.core-nav--recruitment .core-nav-item { flex-direction: column; gap: 3px; min-height: 44px; padding: 2px; color: var(--recruit-muted); font-size: 11px; }
.core-nav--recruitment .core-nav-item.active { color: var(--recruit-accent); background: var(--recruit-soft); }

@media (max-width: 520px) {
  .core-nav-item { flex-direction: column; gap: 2px; padding: 4px 2px; }
  .core-nav-icon { font-size: 14px; }
}
</style>
