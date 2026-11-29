<template>
  <view class="expectations">
    <view class="pub-time-grid">
      <view class="pub-field"><text>每周投入（小时）</text><input v-model="hours" class="pub-control" type="number" aria-label="每周投入小时" placeholder="选填"></view>
      <view class="pub-field"><text>持续周期（周）</text><input v-model="weeks" class="pub-control" type="number" aria-label="预计持续周数" placeholder="选填"></view>
    </view>
    <PublishDateTime v-model:date="deadlineDate" v-model:time="deadlineTime" :fallback-date="today" label="招募截止" optional />
  </view>
</template>

<script setup lang="ts">
import PublishDateTime from '@/components/PublishDateTime.vue'
import { computed } from 'vue'
const props = defineProps<{ modelValue: { weeklyHours?: number; durationWeeks?: number; recruitDeadline?: string } }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: { weeklyHours?: number; durationWeeks?: number; recruitDeadline?: string }): void }>()
const hours = computed({ get: () => props.modelValue.weeklyHours ? String(props.modelValue.weeklyHours) : '', set: v => emit('update:modelValue', { ...props.modelValue, weeklyHours: v ? Number(v) : undefined }) })
const weeks = computed({ get: () => props.modelValue.durationWeeks ? String(props.modelValue.durationWeeks) : '', set: v => emit('update:modelValue', { ...props.modelValue, durationWeeks: v ? Number(v) : undefined }) })
const today = new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10)
const deadline = computed(() => props.modelValue.recruitDeadline || '')
const deadlineDate = computed({
  get: () => deadline.value.slice(0, 10),
  set: value => writeDeadline(value, deadline.value.slice(11, 16) || '12:00'),
})
const deadlineTime = computed({
  get: () => deadline.value.slice(11, 16),
  set: value => writeDeadline(deadline.value.slice(0, 10) || today, value),
})
function writeDeadline(date: string, time: string) {
  emit('update:modelValue', { ...props.modelValue, recruitDeadline: date && time ? date + 'T' + time + ':00' : undefined })
}
</script>

<style scoped>
.expectations { display: grid; gap: 10px; }
</style>
