<template>
  <view class="pub-section" :class="['pub-section--' + tone, { 'is-open': open, 'is-complete': done }]">
    <button class="pub-section-toggle" :aria-expanded="open" @click="$emit('toggle')">
      <text class="pub-node" aria-hidden="true">{{ icon }}</text>
      <text class="pub-section-title">{{ title }}</text>
      <text class="pub-section-value" :class="{ 'is-missing': missing }">{{ summary }}</text>
      <text class="pub-chevron" aria-hidden="true">⌄</text>
    </button>
    <view v-if="open" class="pub-editor"><slot /></view>
  </view>
</template>

<script setup lang="ts">
defineProps<{
  title: string
  icon: string
  tone: 'activity' | 'schedule' | 'people' | 'recruit'
  summary?: string
  open: boolean
  done: boolean
  missing?: boolean
}>()
defineEmits<{ (event: 'toggle'): void }>()
</script>
