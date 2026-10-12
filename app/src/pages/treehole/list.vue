<template>
  <view class="page ul-page">
    <view class="ul-page-header">
      <view><text class="ul-eyebrow">UNILINK · 树洞</text><text class="ul-title">有些话，只对树洞说</text><text class="ul-subtitle">在这里没有人知道你是谁，抱抱彼此，也给彼此善意。</text></view>
      <button class="ul-primary publish-btn" @click="publish"><text>＋</text> 说出心事</button>
    </view>
    <view class="treehole-banner">
      <view><text class="banner-title">同一个树洞，收藏全校的心事</text><text class="banner-copy">匿名发帖，全程不暴露真实身份；遇到违规内容，举报后会由管理后台处理。</text><view class="banner-tags"><text>✓ 随机匿名昵称</text><text>✓ 抱抱一下</text><text>✓ 举报受理</text></view></view>
      <view class="banner-art" aria-hidden="true"><view class="art-ticket ticket-night">🌙<text>匿名心事</text></view><view class="art-ticket ticket-hug">🤗<text>抱抱回应</text></view></view>
    </view>
    <view class="ul-row list-caption"><text class="ul-section-title">本校树洞</text><text class="ul-muted">共 {{ total }} 条心事 · 北京时间 · 按发布时间排序</text></view>
    <view v-if="loadError" class="ul-panel ul-state"><text class="ul-state-symbol">↻</text><text class="ul-state-title">暂时没加载出来</text><text class="ul-muted">请重试，或稍后再来看看。</text><button class="ul-secondary" @click="load(false)">重新加载</button></view>
    <view v-else class="treehole-feed">
      <view v-for="post in posts" :key="post.id" class="ul-panel treehole-card" @click="open(post.id)">
        <view class="treehole-head">
          <text class="treehole-avatar">🎭</text>
          <view style="flex: 1; min-width: 0"><text class="treehole-nickname">{{ post.anonymousNickname }}</text><text class="ul-muted">{{ timeAgo(post.createdAt) }}</text></view>
          <text class="ul-tag ul-tag--gray">匿名</text>
        </view>
        <text class="treehole-content">{{ post.content }}</text>
        <view class="treehole-footer">
          <button class="hug-pill" :class="{ 'is-hugged': post.huggedByMe }" @click.stop="toggleHug(post)">🤗 抱抱 {{ post.hugCount }}</button>
          <button class="report-link" @click.stop="open(post.id)">举报 ↗</button>
        </view>
      </view>
    </view>
    <view v-if="!posts.length && !loading && !loadError" class="ul-panel ul-state"><text class="ul-state-symbol">🌳</text><text class="ul-state-title">树洞里还没有心事</text><text class="ul-muted">说第一句话吧——匿名让每个人都可以被倾听。</text><button class="ul-primary" @click="publish">说出心事</button></view>
    <button v-if="posts.length < total && !loadError" class="ul-secondary load-more" :disabled="loading" @click="load(true)">加载更多心事</button>
    <text v-if="loading" class="loading-text">正在倾听树洞…</text>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onHide, onShow, onUnload } from '@dcloudio/uni-app'
import { hugTreehole, listTreeholePosts, timeAgo, unhugTreehole, type TreeholePost } from '@/api/treehole'
import { ensureCampus } from '@/pages/buddy/guard'
const posts = ref<TreeholePost[]>([])
const loading = ref(false)
const loadError = ref(false)
const total = ref(0)
let page = 0
let revision = 0
let timer: ReturnType<typeof setInterval> | undefined
async function load(more = false) {
  const requestRevision = ++revision
  const nextPage = more ? page + 1 : 1
  loading.value = true
  loadError.value = false
  try {
    const result = await listTreeholePosts(nextPage)
    if (requestRevision !== revision) return
    posts.value = more ? [...posts.value, ...result.items] : result.items
    total.value = result.total; page = nextPage
  } catch (error) { if (requestRevision === revision) loadError.value = true; console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
async function toggleHug(post: TreeholePost) {
  try {
    const updated = post.huggedByMe ? await unhugTreehole(post.id) : await hugTreehole(post.id)
    const index = posts.value.findIndex(item => item.id === post.id)
    if (index >= 0) posts.value[index] = updated
  } catch (error) { console.error(error) }
}
function publish() { uni.navigateTo({ url: '/pages/treehole/create' }) }
function open(id: string) { uni.navigateTo({ url: `/pages/treehole/detail?id=${id}` }) }
function stopTimer() { if (timer) clearInterval(timer); timer = undefined }
onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    await load(false)
    stopTimer()
    timer = setInterval(() => { if (!loading.value) load(false) }, 60000)
  } catch (error) { console.error(error) }
})
onHide(stopTimer)
onUnload(stopTimer)
</script>

<style scoped src="../map/map-ui.css"></style>
<style scoped src="./treehole-ui.css"></style>
