<template>
  <view class="choice-picker">
    <button class="choice-trigger" :aria-expanded="open" @click="toggle">
      <RecruitmentIcon name="filters" />
      <text class="choice-label">{{ label }}</text>
      <text class="choice-value">{{ summary }}</text>
      <RecruitmentIcon name="down" :class="{ 'choice-chevron--open': open }" />
    </button>
    <view v-if="open" class="choice-panel">
      <view v-if="options.length > 7" class="choice-search">
        <RecruitmentIcon name="search" />
        <input v-model="query" :aria-label="'搜索' + label" :placeholder="'搜索' + label" confirm-type="search">
      </view>
      <scroll-view v-if="matches.length" scroll-y class="choice-list" :style="{ height: Math.min(matches.length, 5) * 44 + 'px' }">
        <button v-for="option in matches" :key="option.value" class="choice-row" :aria-pressed="selected.includes(option.value)" @click="choose(option.value)">
          <text>{{ option.label }}</text>
          <view v-if="selected.includes(option.value)" class="choice-check" aria-hidden="true"><RecruitmentIcon name="check" /></view>
        </button>
      </scroll-view>
      <text v-else class="choice-empty" role="status">{{ query.trim() ? '没有匹配的选项' : '暂无可选项' }}</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import RecruitmentIcon from './RecruitmentIcon.vue'

const props = defineProps<{
  label: string
  summary: string
  options: ReadonlyArray<{ value: string; label: string }>
  selected: readonly string[]
  multiple?: boolean
}>()
const emit = defineEmits<{ choose: [value: string] }>()
const open = ref(false)
const query = ref('')
const matches = computed(() => {
  const filter = query.value.trim().toLocaleLowerCase()
  return filter ? props.options.filter(option => option.label.toLocaleLowerCase().includes(filter)) : props.options
})

function toggle() {
  open.value = !open.value
  if (!open.value) query.value = ''
}

function choose(value: string) {
  emit('choose', value)
  if (!props.multiple) toggle()
}
</script>

<style scoped>
.choice-picker {
  --choice-paper: var(--pub-paper, var(--rf-surface, #fffef8));
  --choice-line: var(--pub-line, var(--rf-line, #dce5d9));
  --choice-ink: var(--pub-ink, var(--rf-ink, #263126));
  --choice-accent: var(--pub-accent, var(--rf-accent, #36592d));
  --choice-soft: var(--pub-soft, var(--rf-soft, #e5efce));
  min-width: 0;
}
.choice-trigger, .choice-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
  min-height: 44px;
  margin: 0;
  padding: 0 10px;
  color: var(--choice-ink);
  background: transparent;
  text-align: left;
  font-size: 13px;
  line-height: 1.35;
}
.choice-trigger::after, .choice-row::after { border: 0; }
.choice-trigger { border: 1px solid var(--choice-line); border-radius: 11px; background: var(--choice-paper); }
.choice-label { flex-shrink: 0; font-weight: 700; }
.choice-value { flex: 1; overflow: hidden; color: var(--choice-accent); text-align: right; white-space: nowrap; text-overflow: ellipsis; }
.choice-chevron--open { transform: rotate(180deg); }
.choice-panel { margin-top: 6px; padding: 6px; border: 1px solid var(--choice-line); border-radius: 11px; background: var(--choice-paper); }
.choice-search { display: flex; align-items: center; gap: 8px; margin-bottom: 5px; padding: 0 9px; border: 1px solid var(--choice-line); border-radius: 8px; }
.choice-search input { flex: 1; min-width: 0; height: 40px; color: var(--choice-ink); }
.choice-row { height: 44px; justify-content: space-between; overflow: hidden; border-radius: 7px; }
.choice-row text:first-child { overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.choice-row[aria-pressed="true"] { color: var(--choice-accent); background: var(--choice-soft); font-weight: 700; }
.choice-check { flex-shrink: 0; }
.choice-empty { display: block; padding: 12px 9px; color: var(--choice-ink); font-size: 12px; }
</style>
