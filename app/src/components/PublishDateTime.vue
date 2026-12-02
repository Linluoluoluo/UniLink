<template>
  <view class="pub-datetime">
    <view class="pub-time-label">
      <text class="pub-time-dot" :class="{ 'pub-time-dot--optional': optional }" aria-hidden="true" />
      <text>{{ label }}</text>
      <text v-if="optional" class="pub-muted">选填</text>
      <button v-if="optional && (date || time)" class="pub-time-clear" :aria-label="'清除' + label" @click="clear">清除</button>
    </view>
    <view class="pub-time-grid">
      <picker class="pub-picker" mode="date" :value="date || fallbackDate" @change="pickDate">
        <view class="pub-control pub-date-tile" :class="{ 'is-placeholder': !date }">
          <view aria-hidden="true"><RecruitmentIcon name="calendar" /></view><text>{{ date ? Number(date.slice(5, 7)) + ' 月 ' + Number(date.slice(8, 10)) + ' 日' : '选择日期' }}</text>
        </view>
      </picker>
      <picker class="pub-picker" mode="time" :value="time || '19:30'" @change="pickTime">
        <view class="pub-control pub-date-tile" :class="{ 'is-placeholder': !time }">
          <view aria-hidden="true"><RecruitmentIcon name="clock" /></view><text>{{ time || '选择时间' }}</text>
        </view>
      </picker>
    </view>
  </view>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
const props = defineProps<{
  label: string
  date: string
  time: string
  fallbackDate?: string
  optional?: boolean
}>()
const emit = defineEmits<{
  (event: 'update:date', value: string): void
  (event: 'update:time', value: string): void
}>()

function pickDate(event: { detail: { value: string } }) {
  emit('update:date', event.detail.value)
}

function pickTime(event: { detail: { value: string } }) {
  if (!props.date && props.fallbackDate) emit('update:date', props.fallbackDate)
  emit('update:time', event.detail.value)
}

function clear() {
  emit('update:date', '')
  emit('update:time', '')
}
</script>
