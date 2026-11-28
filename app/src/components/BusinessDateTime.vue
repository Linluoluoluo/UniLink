<template><view class="date-time"><picker mode="date" :value="date" @change="pickDate"><button class="ul-secondary">{{ date || '选择日期' }}</button></picker><picker mode="time" :value="time" @change="pickTime"><button class="ul-secondary">{{ time || '选择时间' }}</button></picker><text class="ul-help">北京时间</text></view></template>
<script setup lang="ts">
import { computed } from 'vue'
const props = defineProps<{ modelValue: string }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: string): void }>()
const today = () => new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10)
const date = computed(() => props.modelValue.slice(0, 10)), time = computed(() => props.modelValue.slice(11, 16))
function pickDate(e: { detail: { value: string } }) { emit('update:modelValue', `${e.detail.value}T${time.value || '12:00'}:00`) }
function pickTime(e: { detail: { value: string } }) { emit('update:modelValue', `${date.value || today()}T${e.detail.value}:00`) }
</script><style scoped>@import '../pages/buddy/buddy-ui.css';.date-time{display:flex;align-items:center;gap:8px;flex-wrap:wrap}</style>
