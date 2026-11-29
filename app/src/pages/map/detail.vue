<template>
  <view class="page refined-page rf-campus ul-page">
    <view v-if="post" class="ul-panel event-panel">
      <view class="ul-row"><view class="event-category"><text class="event-icon">{{ post.visibilityMode === 'capsule' ? '⏳' : '📍' }}</text><text>{{ post.visibilityMode === 'capsule' ? '时间胶囊' : '地图帖' }}</text></view><text v-if="post.visibilityMode === 'capsule'" class="ul-tag ul-tag--amber">已于 {{ beijingTime(post.capsuleVisibleAt || '') }} 解锁</text><text v-else class="ul-tag ul-tag--green">校园足迹</text></view>
      <text class="ul-title event-title">{{ post.title }}</text>
      <view v-if="post.tags.length" class="event-tags"><text v-for="tag in post.tags" :key="tag" class="ul-tag ul-tag--gray">{{ tag }}</text></view>
      <view class="event-facts">
        <view v-if="post.locationName || post.locationText"><text class="fact-icon">⌖</text><view><text class="fact-label">地点</text><text class="fact-value">{{ post.locationName || post.locationText }}</text></view></view>
        <view><text class="fact-icon">◷</text><view><text class="fact-label">发布时间 · 北京时间</text><text class="fact-value">{{ beijingTime(post.createdAt) }}</text></view></view>
        <view><text class="fact-icon">◴</text><view><text class="fact-label">{{ post.visibilityMode === 'capsule' ? '到期淡出' : '自动淡出' }}</text><text class="fact-value">{{ beijingTime(post.expiresAt) }}</text></view></view>
      </view>
      <view v-if="post.images.length" class="image-block"><view class="ul-section-title">照片</view><view class="image-grid"><image v-for="(image, index) in post.images" :key="image" class="preview-image" :src="image" mode="aspectFill" @click="preview(index)" /></view></view>
      <view class="description-block"><text class="ul-section-title">{{ post.visibilityMode === 'capsule' ? '写给未来的话' : '关于这篇足迹' }}</text><text class="content">{{ post.content || (post.visibilityMode === 'capsule' ? '胶囊里没有留下文字，只有此刻的心情。' : '作者没有留下文字，只有这个地点。') }}</text></view>
      <view v-if="post.visibilityMode === 'capsule'" class="capsule-note"><text>⏳</text><text>这颗胶囊在 {{ beijingTime(post.capsuleVisibleAt || '') }} 解锁。解锁前，它一直安静地躺在校园地图里。</text></view>
    </view>
    <view v-if="!post" class="ul-panel ul-state"><text class="ul-state-symbol">{{ loading ? '◷' : '↻' }}</text><text class="ul-state-title">{{ loading ? '正在翻开这篇记忆' : '暂时没有获取到帖子' }}</text><text class="ul-muted">{{ loading ? '马上就好，稍等一下。' : '帖子可能已淡出或还未解锁，也可以重新加载试试。' }}</text><button v-if="!loading" class="ul-secondary" @click="load">重新加载</button></view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { beijingTime } from '@/api/buddy'
import { getMapPost, type MapPost } from '@/api/map'
import { ensureCampus } from '@/pages/buddy/guard'
const post = ref<MapPost | null>(null)
const loading = ref(true)
let id = ''
onLoad(options => { id = String(options?.id ?? '') })
onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    await load()
  } catch (error) { loading.value = false; console.error(error) }
})
async function load() {
  if (!id) return
  loading.value = true
  try { post.value = await getMapPost(id) }
  catch (error) { post.value = null; console.error(error) }
  finally { loading.value = false }
}
function preview(index: number) {
  uni.previewImage({ urls: post.value?.images ?? [], current: index })
}
</script>

<style scoped src="./map-ui.css"></style>
<style scoped>
.event-panel { padding: 30px; }.event-category { display: flex; align-items: center; gap: 11px; color: #8591ac; font-size: 12px; }.event-icon { display: flex; align-items: center; justify-content: center; width: 44px; height: 44px; border-radius: 13px; background: #f4f6fc; font-size: 25px; }.event-title { margin-top: 23px; font-size: 26px; }.event-tags { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 15px; }
.event-facts { display: grid; grid-template-columns: minmax(0, 1fr); gap: 22px; margin-top: 29px; padding: 23px 0; border-top: 1px solid #edf0f6; border-bottom: 1px solid #edf0f6; }.event-facts > view { display: flex; gap: 13px; align-items: flex-start; }.fact-icon { color: #91a0c8; font-size: 23px; width: 25px; line-height: 1.5; flex-shrink: 0; }.fact-label { display: block; color: #7b899f; font-size: 10px; }.fact-value { display: block; margin-top: 6px; color: #66738e; font-size: 14px; overflow-wrap: anywhere; }
.image-block { margin-top: 25px; }.image-block .ul-section-title { font-size: 15px; }.image-grid { display: flex; flex-wrap: wrap; gap: 12px; margin-top: 14px; }.image-grid .preview-image { width: 128px; height: 128px; border-radius: 12px; border: 1px solid #e7ebf3; }
.description-block { margin-top: 25px; }.description-block .ul-section-title { font-size: 15px; }.content { display: block; margin-top: 14px; color: #6c7b93; font-size: 13px; line-height: 1.9; white-space: pre-wrap; overflow-wrap: anywhere; }
.capsule-note { display: flex; align-items: center; gap: 10px; margin-top: 25px; padding: 14px 17px; background: #f7f9fd; border-radius: 11px; color: #77879f; font-size: 11px; }.capsule-note text:first-child { font-size: 20px; }
@media (max-width: 600px) { .event-panel { padding: 24px; }.event-title { font-size: 23px; }.image-grid .preview-image { width: 104px; height: 104px; } }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
