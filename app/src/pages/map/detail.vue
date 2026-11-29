<template>
  <view class="page refined-page rf-campus ul-page">
    <view v-if="post" class="ul-panel event-panel">
      <view class="ul-row"><view class="event-category"><text class="event-icon">{{ post.visibilityMode === 'capsule' ? '⏳' : '📍' }}</text><text>{{ post.visibilityMode === 'capsule' ? '时间胶囊' : '地图帖' }}</text></view><text v-if="post.visibilityMode === 'capsule'" class="ul-tag ul-tag--amber">已于 {{ beijingTime(post.capsuleVisibleAt || '') }} 解锁</text><text v-else class="ul-tag ul-tag--green">校园足迹</text></view>
      <text class="ul-title event-title">{{ post.title }}</text>
      <text class="event-author">{{ post.mine ? '我' : (post.authorNickname || '同校同学') }} 发布</text>
      <view v-if="post.tags.length" class="event-tags"><text v-for="tag in post.tags" :key="tag" class="ul-tag ul-tag--gray">{{ tag }}</text></view>
      <view class="event-facts">
        <view v-if="post.locationName || post.locationText"><text class="fact-icon">⌖</text><view><text class="fact-label">地点</text><text class="fact-value">{{ post.locationName || post.locationText }}</text></view></view>
        <view><text class="fact-icon">◷</text><view><text class="fact-label">发布时间 · 北京时间</text><text class="fact-value">{{ beijingTime(post.createdAt) }}</text></view></view>
        <view><text class="fact-icon">◴</text><view><text class="fact-label">{{ post.visibilityMode === 'capsule' ? '到期淡出' : '自动淡出' }}</text><text class="fact-value">{{ beijingTime(post.expiresAt) }}</text></view></view>
      </view>
      <view v-if="post.images.length" class="image-block"><view class="ul-section-title">照片</view><view class="image-grid"><image v-for="(image, index) in post.images" :key="image" class="preview-image" :src="image" mode="aspectFill" @click="preview(index)" /></view></view>
      <view class="description-block"><text class="ul-section-title">{{ post.visibilityMode === 'capsule' ? '写给未来的话' : '关于这篇足迹' }}</text><text class="content">{{ post.content || (post.visibilityMode === 'capsule' ? '胶囊里没有留下文字，只有此刻的心情。' : '作者没有留下文字，只有这个地点。') }}</text></view>
      <view v-if="post.visibilityMode === 'capsule'" class="capsule-note"><text>⏳</text><text>这颗胶囊在 {{ beijingTime(post.capsuleVisibleAt || '') }} 解锁。解锁前，它一直安静地躺在校园地图里。</text></view>
      <view class="event-actions">
        <button class="like-pill" :class="{ 'is-liked': post.likedByMe }" :disabled="liking" @click="toggleLike">{{ post.likedByMe ? '♥ 已赞' : '♡ 点赞' }} {{ post.likeCount }}</button>
        <button v-if="post.lng !== null && post.lat !== null" class="ul-secondary" @click="openOnMap">在地图上看</button>
      </view>
    </view>
    <view v-if="post" class="ul-panel comment-panel">
      <text class="ul-section-title">评论 {{ comments.length }}</text>
      <view v-if="!comments.length" class="comment-empty">还没有评论，说点什么吧。</view>
      <view v-for="comment in comments" :key="comment.id" class="comment-item" @click="startReply(comment)">
        <view class="comment-avatar">{{ (comment.nickname || '同').slice(0, 1) }}</view>
        <view class="comment-body">
          <view class="comment-meta"><text class="comment-name">{{ comment.nickname }}</text><text v-if="comment.mine" class="comment-mine">我</text><text class="comment-time">{{ timeAgo(comment.createdAt) }}</text></view>
          <text class="comment-text"><text v-if="comment.replyToName" class="comment-reply-to">回复 {{ comment.replyToName }}：</text>{{ comment.content }}</text>
        </view>
      </view>
    </view>
    <view v-if="post" class="composer-space" />
    <view v-if="post" class="composer">
      <view v-if="replyTarget" class="composer-reply"><text>回复 {{ replyTarget.nickname }}</text><button class="composer-cancel" @click="replyTarget = null">取消</button></view>
      <view class="composer-row">
        <input v-model="draft" class="composer-input" maxlength="500" confirm-type="send" aria-label="评论" :placeholder="replyTarget ? `回复 ${replyTarget.nickname}` : '友善评论这篇足迹'" @confirm="send">
        <button class="composer-send" :disabled="sending || !draft.trim()" @click="send">发送</button>
      </view>
    </view>
    <view v-if="!post" class="ul-panel ul-state"><text class="ul-state-symbol">{{ loading ? '◷' : '↻' }}</text><text class="ul-state-title">{{ loading ? '正在翻开这篇记忆' : '暂时没有获取到帖子' }}</text><text class="ul-muted">{{ loading ? '马上就好，稍等一下。' : '帖子可能已淡出或还未解锁，也可以重新加载试试。' }}</text><button v-if="!loading" class="ul-secondary" @click="load">重新加载</button></view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { beijingTime } from '@/api/buddy'
import { commentMapPost, getMapPost, likeMapPost, listMapComments, unlikeMapPost, type MapComment, type MapPost } from '@/api/map'
import { timeAgo } from '@/api/treehole'
import { ensureCampus } from '@/pages/buddy/guard'
const post = ref<MapPost | null>(null)
const comments = ref<MapComment[]>([])
const draft = ref('')
const sending = ref(false)
const liking = ref(false)
const replyTarget = ref<MapComment | null>(null)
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
  try {
    const [detail, thread] = await Promise.all([getMapPost(id), listMapComments(id)])
    post.value = detail
    comments.value = thread
  }
  catch (error) { post.value = null; console.error(error) }
  finally { loading.value = false }
}
async function toggleLike() {
  if (!post.value || liking.value) return
  liking.value = true
  try { post.value = post.value.likedByMe ? await unlikeMapPost(id) : await likeMapPost(id) }
  catch (error) { console.error(error) }
  finally { liking.value = false }
}
function startReply(comment: MapComment) {
  if (!comment.mine) replyTarget.value = comment
}
async function send() {
  const content = draft.value.trim()
  if (!content || sending.value) return
  sending.value = true
  try {
    const created = await commentMapPost(id, content, replyTarget.value?.id ?? null)
    comments.value = [...comments.value, created]
    draft.value = ''
    replyTarget.value = null
  } catch (error) { console.error(error) }
  finally { sending.value = false }
}
function openOnMap() {
  uni.navigateTo({ url: `/pages/map/viewer?focus=${id}` })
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
.event-author { display: block; margin-top: 8px; color: #7b899f; font-size: 12px; }
.event-actions { display: flex; gap: 10px; margin-top: 20px; }
.like-pill { min-height: 40px; margin: 0; padding: 0 18px; border: 1px solid #f1cdd3; border-radius: 20px; color: #b04a5c; background: #fff6f7; font-size: 13px; font-weight: 650; line-height: 38px; }
.like-pill.is-liked { color: #fff; background: #c4566a; border-color: #c4566a; }
.like-pill::after, .composer-cancel::after, .composer-send::after { border: 0; }
.comment-panel { display: grid; gap: 12px; }
.comment-empty { padding: 12px 0; color: #8a96aa; font-size: 13px; text-align: center; }
.comment-item { display: grid; grid-template-columns: 32px minmax(0, 1fr); gap: 10px; padding-top: 12px; border-top: 1px solid #edf0f6; }
.comment-avatar { display: grid; place-items: center; width: 32px; height: 32px; border-radius: 10px; color: #2f5d55; background: #dcefe4; font-size: 13px; font-weight: 750; }
.comment-body { display: grid; gap: 3px; min-width: 0; }
.comment-meta { display: flex; align-items: center; gap: 6px; }
.comment-name { color: #435069; font-size: 13px; font-weight: 700; }
.comment-mine { padding: 0 6px; border-radius: 5px; color: #2f6b52; background: #dcefe4; font-size: 10px; }
.comment-time { margin-left: auto; color: #98a2b6; font-size: 11px; }
.comment-text { color: #4c5a74; font-size: 14px; line-height: 1.7; overflow-wrap: anywhere; }
.comment-reply-to { color: #2f6b52; font-weight: 650; }
.composer-space { height: 76px; }
.composer { position: fixed; left: 0; right: 0; bottom: 0; z-index: 10; display: grid; gap: 6px; padding: 9px max(14px, calc((100% - 760px) / 2)) calc(9px + env(safe-area-inset-bottom, 0px)); border-top: 1px solid #e3e8ef; background: #fffefa; box-shadow: 0 -4px 14px #22392d12; }
.composer-reply { display: flex; align-items: center; justify-content: space-between; color: #2f6b52; font-size: 12px; }
.composer-cancel { margin: 0; padding: 0 6px; color: #8a96aa; background: transparent; font-size: 12px; line-height: 24px; }
.composer-row { display: flex; gap: 8px; }
.composer-input { flex: 1; min-width: 0; height: 40px; padding: 0 12px; border: 1px solid #dfe5ee; border-radius: 12px; background: #fff; font-size: 14px; }
.composer-send { flex-shrink: 0; min-width: 64px; height: 40px; margin: 0; border-radius: 12px; color: #fff; background: #2f6b52; font-size: 14px; font-weight: 700; line-height: 40px; }
.composer-send[disabled] { opacity: .5; }
@media (max-width: 600px) { .event-panel { padding: 24px; }.event-title { font-size: 23px; }.image-grid .preview-image { width: 104px; height: 104px; } }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
