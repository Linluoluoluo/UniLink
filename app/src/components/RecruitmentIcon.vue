<template>
  <view class="recruitment-icon" :style="{ '--icon-mask': mask }" aria-hidden="true" />
</template>

<script setup lang="ts">
import { computed } from 'vue'

const icons = {
  place: '<path d="M19 10c0 5-7 10-7 10S5 15 5 10a7 7 0 0 1 14 0Z"/><circle cx="12" cy="10" r="2.3"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3.5 2"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  down: '<path d="m6 9 6 6 6-6"/>',
  next: '<path d="m9 6 6 6-6 6"/>',
  sparkle: '<path d="M10 3c0 4-2.5 6.5-6.5 6.5C7.5 9.5 10 12 10 16c0-4 2.5-6.5 6.5-6.5C12.5 9.5 10 7 10 3ZM18 13v6m-3-3h6M18 3v4m-2-2h4"/>',
  filters: '<path d="M4 6h4m5 0h7M8 3v6M4 12h9m5 0h2m-7-3v6M4 18h2m5 0h9M6 15v6"/>',
  sport: '<path d="M2 12h4l3-7 4 14 3-7h6"/>',
  meal: '<path d="M4 3v5a3 3 0 0 0 6 0V3M7 3v18m12-18c-2.3 2-4 5.8-4 9h4m0-9v18"/>',
  study: '<path d="M12 6a7 7 0 0 0-5-2H3v14h4a7 7 0 0 1 5 2 7 7 0 0 1 5-2h4V4h-4a7 7 0 0 0-5 2Zm0 0v14"/>',
  travel: '<rect x="4" y="4" width="16" height="13" rx="3"/><path d="M4 11h16m-13 6v3m10-3v3m-9-6h.1m7.9 0h.1"/>',
  leisure: '<rect x="4" y="7" width="16" height="13" rx="2"/><path d="M4 11h16M5 7l4-4m2 4 4-4m2 4 3-3"/>',
  campus: '<path d="m3 9 9-5 9 5-9 5-9-5Zm4 3v5c3 2.5 7 2.5 10 0v-5m4-3v6"/>',
  people: '<circle cx="9" cy="7" r="3"/><path d="M3 20v-2a5 5 0 0 1 5-5h2a5 5 0 0 1 5 5v2m1-16a3 3 0 0 1 0 6m2 3a4 4 0 0 1 3 4v3"/>',
  team: '<rect x="3" y="12" width="7" height="7" rx="1"/><circle cx="17" cy="16" r="4"/><path d="m12 3 4 6H8l4-6Z"/>',
  calendar: '<rect x="3" y="5" width="18" height="15" rx="2"/><path d="M7 3v4m10-4v4M3 10h18M7 14h2m3 0h2m3 0h1"/>',
  chat: '<path d="M20 11a8 8 0 0 1-11.5 7.2L4 20l1.8-4.5A8 8 0 1 1 20 11Z"/>',
  profile: '<circle cx="12" cy="7" r="3.5"/><path d="M5 20v-2a5 5 0 0 1 5-5h4a5 5 0 0 1 5 5v2"/>',
  search: '<circle cx="10.5" cy="10.5" r="6"/><path d="m15 15 5 5"/>',
  news: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M7 8h10M7 12h10M7 16h6"/>',
  heart: '<path d="M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10Z"/>',
  bookmark: '<path d="M6 3h12v18l-6-4-6 4V3Z"/>',
  map: '<path d="m3 6 6-3 6 3 6-3v15l-6 3-6-3-6 3V6Z"/><path d="M9 3v15m6-12v15"/>',
}

const props = defineProps<{ name: keyof typeof icons }>()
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
