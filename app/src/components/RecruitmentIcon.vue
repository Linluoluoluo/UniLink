<template>
  <view class="recruitment-icon" :style="{ '--icon-mask': mask }" aria-hidden="true" />
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { icons, type IconName } from './icons'

const props = defineProps<{ name: IconName }>()
const mask = computed(() => {
  const drawing = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="black" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">' + icons[props.name] + '</svg>'
  return `url("data:image/svg+xml,${encodeURIComponent(drawing)}")`
})
</script>

<style scoped>
.recruitment-icon {
  display: inline-block;
  width: var(--recruit-icon-size, 15px);
  height: var(--recruit-icon-size, 15px);
  flex-shrink: 0;
  background: currentColor;
  -webkit-mask: var(--icon-mask) center / contain no-repeat;
  mask: var(--icon-mask) center / contain no-repeat;
}
</style>
