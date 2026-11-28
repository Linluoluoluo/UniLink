<template><view class="fields"><text class="ul-label">合作投入与招募期限</text><input v-model="hours" class="ul-input" type="number" placeholder="每周预计投入小时，选填"><input v-model="weeks" class="ul-input" type="number" placeholder="预计持续周数，选填"><BusinessDateTime v-model="deadline" /></view></template>
<script setup lang="ts">
import BusinessDateTime from '@/components/BusinessDateTime.vue'
import { computed } from 'vue'
const props = defineProps<{ modelValue: { weeklyHours?: number; durationWeeks?: number; recruitDeadline?: string } }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: { weeklyHours?: number; durationWeeks?: number; recruitDeadline?: string }): void }>()
const hours = computed({ get: () => props.modelValue.weeklyHours ? String(props.modelValue.weeklyHours) : '', set: v => emit('update:modelValue', { ...props.modelValue, weeklyHours: v ? Number(v) : undefined }) })
const weeks = computed({ get: () => props.modelValue.durationWeeks ? String(props.modelValue.durationWeeks) : '', set: v => emit('update:modelValue', { ...props.modelValue, durationWeeks: v ? Number(v) : undefined }) })
const deadline = computed({ get: () => props.modelValue.recruitDeadline || '', set: v => emit('update:modelValue', { ...props.modelValue, recruitDeadline: v || undefined }) })
</script><style scoped>@import '../pages/buddy/buddy-ui.css';.fields{display:flex;flex-direction:column;gap:10px}</style>
