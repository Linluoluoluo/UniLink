<template>
  <view class="core-nav" :style="{ gridTemplateColumns: `repeat(${visibleItems.length}, minmax(0, 1fr))` }" aria-label="核心功能导航">
    <button
      v-for="item in visibleItems"
      :key="item.key"
      class="core-nav-item"
      :class="{ active: item.key === active }"
      @click="open(item)"
    >
      <text class="core-nav-icon" aria-hidden="true">{{ item.icon }}</text>
      <text>{{ item.label }}</text>
      <text v-if="item.key === active" class="active-dot" aria-hidden="true" />
    </button>
  </view>
</template>

<script setup lang="ts">
import { computed } from 'vue'

type NavKey = 'discover' | 'buddy' | 'team' | 'activity' | 'profile'

interface NavItem {
  key: NavKey
  label: string
  icon: string
  url: string
}

const props = withDefaults(defineProps<{ active: NavKey; student?: boolean }>(), { student: true })

const items: NavItem[] = [
  { key: 'discover', label: '发现', icon: '⌂', url: '/pages/index/index' },
  { key: 'buddy', label: '找搭子', icon: '◎', url: '/pages/buddy/list' },
  { key: 'team', label: '组队', icon: '◇', url: '/pages/team/list' },
  { key: 'activity', label: '活动', icon: '◷', url: '/pages/activity/list' },
  { key: 'profile', label: '我的', icon: '♙', url: '/pages/profile/index' },
]
const visibleItems = computed(() => props.student ? items : items.filter(item => ['discover', 'activity', 'profile'].includes(item.key)))

function open(item: NavItem) {
  if (item.key === props.active) return
  if (item.key === 'discover') {
    uni.reLaunch({ url: item.url })
    return
  }
  uni.redirectTo({ url: item.url })
}
</script>

<style scoped>
.core-nav {
  position: sticky;
  top: 10px;
  z-index: 20;
  display: grid;
  gap: 4px;
  width: min(100%, 620px);
  margin: 0 auto;
  padding: 5px;
  box-sizing: border-box;
  border: 1px solid rgba(216, 226, 219, 0.88);
  border-radius: 17px;
  background: rgba(255, 255, 255, 0.9);
  box-shadow: 0 12px 32px rgba(30, 67, 51, 0.08);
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
.active-dot { position: absolute; right: 8px; top: 8px; width: 5px; height: 5px; border-radius: 50%; background: var(--ul-coral, #eb745f); }

@media (max-width: 420px) {
  .core-nav-item { flex-direction: column; gap: 2px; padding: 4px 2px; }
  .core-nav-icon { font-size: 14px; }
}
</style>
