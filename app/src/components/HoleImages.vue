<template>
  <view v-if="images.length" class="hole-images" :class="['is-' + layout, 'count-' + images.length]" @click.stop>
    <image
      v-for="(path, index) in images"
      :key="path"
      class="hole-image"
      :src="src(path)"
      :mode="images.length === 1 && layout === 'detail' ? 'widthFix' : 'aspectFill'"
      lazy-load
      :aria-label="`树洞配图 ${index + 1}`"
      @click="preview(index)"
    />
  </view>
</template>

<script setup lang="ts">
import { resolveApiUrl } from '@/utils/request'

const props = withDefaults(defineProps<{ images?: string[]; layout?: 'feed' | 'detail' }>(), {
  images: () => [],
  layout: 'feed',
})

function src(path: string) { return resolveApiUrl(path) }
function preview(index: number) {
  const urls = props.images.map(src)
  uni.previewImage({ urls, current: urls[index] })
}
</script>

<style scoped>
.hole-images { display: grid; gap: 6px; margin-top: 12px; }
.hole-images.count-1 { grid-template-columns: minmax(0, 1fr); }
.hole-images.count-2 { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.hole-images.count-3 { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.hole-image { display: block; width: 100%; height: auto; aspect-ratio: 1 / 1; border-radius: var(--td-radius-default, 8px); background: var(--td-bg-color-secondarycontainer, #f3f3f3); cursor: zoom-in; }
.is-feed.count-1 .hole-image { max-width: 66%; aspect-ratio: 4 / 3; }
.is-detail.count-1 .hole-image { aspect-ratio: auto; max-height: 520px; }
</style>
