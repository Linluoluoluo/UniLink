<template>
  <view class="pub-section" :class="['pub-section--' + tone, { 'is-open': open, 'is-complete': done }]">
    <button class="pub-section-toggle" :aria-expanded="open" @click="$emit('toggle')">
      <view class="pub-node" aria-hidden="true"><RecruitmentIcon :name="icon" /></view>
      <text class="pub-section-title">{{ title }}</text>
      <text class="pub-section-value" :class="{ 'is-missing': missing }">{{ summary }}</text>
      <view class="pub-chevron" aria-hidden="true"><RecruitmentIcon name="down" /></view>
    </button>
    <view v-if="open" class="pub-editor"><slot /></view>
  </view>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import type { IconName } from '@/components/icons'
defineProps<{
  title: string
  icon: IconName
  tone: 'activity' | 'schedule' | 'people' | 'recruit'
  summary?: string
  open: boolean
  done: boolean
  missing?: boolean
}>()
defineEmits<{ (event: 'toggle'): void }>()
</script>
