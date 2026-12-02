<template>
  <view class="publish-page" :class="'publish-page--' + palette">
    <view class="publish-shell">
      <view class="publish-bar">
        <button class="pub-back" aria-label="返回" @click="goBack"><RecruitmentIcon name="back" /></button>
        <text class="pub-page-title">{{ pageTitle }}</text>
        <t-button theme="primary" size="small" :disabled="disabled || busy" :loading="busy" @click="$emit('publish')">{{ busy ? busyLabel || '发布中…' : action }}</t-button>
      </view>
      <view class="pub-hero">
        <view class="pub-hero-copy">
          <text v-if="kind !== pageTitle && kind !== headline" class="pub-kind">{{ kind }}</text>
          <text class="pub-headline">{{ headline }}</text>
        </view>
        <view class="pub-mark" aria-hidden="true"><RecruitmentIcon :name="mark" /></view>
        <view class="pub-progress" aria-live="polite">
          <text>{{ completed }} / {{ steps.length }} 项已就绪</text>
          <view class="pub-progress-track" aria-hidden="true">
            <view v-for="(ready, index) in steps" :key="index" :class="{ 'is-ready': ready }" />
          </view>
        </view>
      </view>
      <view class="pub-body">
        <view class="pub-form"><slot /></view>
        <slot name="summary" />
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import type { IconName } from '@/components/icons'
import { computed } from 'vue'
import './publish-composer.css'

const props = defineProps<{
  palette: 'strawberry' | 'blueberry' | 'citrus' | 'lime' | 'grape' | 'sunset'
  pageTitle: string
  action: string
  headline: string
  kind: string
  mark: IconName
  steps: readonly boolean[]
  fallback: string
  disabled: boolean
  busy: boolean
  busyLabel?: string
}>()

defineEmits<{ (event: 'publish'): void }>()
const completed = computed(() => props.steps.filter(Boolean).length)

function goBack() {
  if (getCurrentPages().length > 1) {
    uni.navigateBack()
    return
  }
  uni.reLaunch({ url: props.fallback })
}
</script>
