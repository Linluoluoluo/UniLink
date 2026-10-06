<template>
  <el-select :model-value="modelValue" placeholder="选择学校" @change="change">
    <el-option v-for="school in schools" :key="school.id" :label="school.name" :value="school.id" />
  </el-select>
</template>
<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { listSchools, type SchoolItem } from '@/api/school'
defineProps<{ modelValue: number | null }>()
const emit = defineEmits<{ (event: 'update:modelValue', value: number): void; (event: 'change'): void }>()
const schools = ref<SchoolItem[]>([])
function change(value: number) { emit('update:modelValue', value); emit('change') }
onMounted(async () => {
  try { schools.value = await listSchools(); if (schools.value[0]) change(schools.value[0].id) }
  catch (error) { console.error(error) }
})
</script>
