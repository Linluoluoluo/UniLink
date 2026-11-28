<template>
  <view class="pub-counter">
    <text>{{ label }}</text>
    <view class="pub-stepper">
      <button :aria-label="'减少' + label" :disabled="modelValue <= min || disabled" @click="setValue(modelValue - 1)">−</button>
      <input v-model="draft" type="number" :aria-label="label" :disabled="disabled" @blur="commitDraft">
      <button :aria-label="'增加' + label" :disabled="modelValue >= max || disabled" @click="setValue(modelValue + 1)">＋</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'

const props = defineProps<{ modelValue: number; label: string; min: number; max: number; disabled?: boolean }>()
const emit = defineEmits<{ (event: 'update:modelValue', value: number): void }>()
const draft = ref(String(props.modelValue))
watch(() => props.modelValue, value => { draft.value = String(value) })

function setValue(value: number) {
  const clamped = Math.min(props.max, Math.max(props.min, Math.trunc(value)))
  draft.value = String(clamped)
  emit('update:modelValue', clamped)
}

function commitDraft() {
  const value = String(draft.value).trim()
  setValue(value && Number.isFinite(Number(value)) ? Number(value) : props.modelValue)
}
</script>
