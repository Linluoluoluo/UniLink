<template>
  <view class="page refined-page rf-plum ul-page">
    <view v-if="post" class="ul-panel detail-card">
      <view class="treehole-head">
        <text class="treehole-avatar">🎭</text>
        <view style="flex: 1; min-width: 0"><text class="treehole-nickname">{{ post.anonymousNickname }}</text><text class="ul-muted">{{ timeAgo(post.createdAt) }} · 匿名发布</text></view>
        <text class="ul-tag ul-tag--gray">树洞</text>
      </view>
      <text class="treehole-content">{{ post.content }}</text>
      <view class="treehole-footer">
        <view class="detail-actions">
          <button class="hug-pill" :class="{ 'is-hugged': post.huggedByMe }" @click="toggleHug">🤗 抱抱 {{ post.hugCount }}</button>
          <button class="rf-link" @click="chooseReason">举报</button>
        </view>
      </view>
    </view>
    <view v-if="!post" class="ul-panel ul-state"><text class="ul-state-symbol">{{ loading ? '◷' : '↻' }}</text><text class="ul-state-title">{{ loading ? '正在倾听这条心事' : '帖子不存在或已下架' }}</text><text class="ul-muted">{{ loading ? '马上就好，稍等一下。' : '它可能已被举报处理，或从树洞里消失了。' }}</text><button v-if="!loading" class="ul-secondary" @click="load">重新加载</button></view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { getTreeholePost, hugTreehole, reportReasons, reportTreehole, timeAgo, unhugTreehole, type TreeholePost } from '@/api/treehole'
import { ensureCampus } from '@/pages/buddy/guard'
const post = ref<TreeholePost | null>(null)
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
  try { post.value = await getTreeholePost(id) }
  catch (error) { post.value = null; console.error(error) }
  finally { loading.value = false }
}
async function toggleHug() {
  if (!post.value) return
  try { post.value = post.value.huggedByMe ? await unhugTreehole(id) : await hugTreehole(id) }
  catch (error) { console.error(error) }
}
function chooseReason() {
  uni.showActionSheet({
    itemList: reportReasons,
    success: ({ tapIndex }) => confirmReport(reportReasons[tapIndex]),
  })
}
function confirmReport(reason: string) {
  uni.showModal({
    title: '举报这条树洞',
    content: `将以「${reason}」举报这条匿名帖子，管理后台可溯源处理。确认举报？`,
    confirmText: '确认举报',
    confirmColor: '#bc6670',
    success: async ({ confirm }) => {
      if (!confirm) return
      try {
        await reportTreehole(id, reason)
        uni.showToast({ title: '已提交举报，等待处理', icon: 'none' })
      } catch (error) { console.error(error) }
    },
  })
}
</script>

<style scoped src="../map/map-ui.css"></style>
<style scoped src="./treehole-ui.css"></style>

<style scoped src="../../components/refined-mobile.css"></style>
