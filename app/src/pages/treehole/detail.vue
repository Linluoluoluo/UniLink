<template>
  <view class="page refined-page ul-page hole-detail">
    <view v-if="post" class="ul-panel detail-card">
      <view class="treehole-head">
        <AnonAvatar class="treehole-avatar" :seed="post.anonymousNickname" :size="42" />
        <view style="flex: 1; min-width: 0"><text class="treehole-nickname">{{ post.anonymousNickname }}</text><text class="ul-muted">{{ timeAgo(post.createdAt) }} · 匿名发布</text></view>
        <text class="ul-tag ul-tag--gray">{{ post.topic ? '#' + post.topic : '树洞' }}</text>
      </view>
      <text class="treehole-content">{{ post.content }}</text>
      <view class="treehole-footer">
        <view class="detail-actions">
          <button class="hug-pill" :class="{ 'is-hugged': post.huggedByMe }" @click="toggleHug"><RecruitmentIcon name="heart" />抱抱 {{ post.hugCount }}</button>
          <button class="rf-link" @click="chooseReason()">举报</button>
        </view>
      </view>
    </view>

    <view v-if="post" class="ul-panel thread">
      <view class="thread-head"><text class="ul-section-title">回复 {{ comments.length }}</text><text class="ul-muted">同一帖内称呼固定：洞主 / 同学A / 同学B…</text></view>
      <view v-if="!comments.length" class="thread-empty">还没有回复。</view>
      <view v-for="comment in comments" :key="comment.id" class="thread-item" @click="startReply(comment)">
        <view class="thread-avatar" :class="{ 'is-host': comment.host }">{{ comment.host ? '洞' : comment.anonymousName.slice(-1) }}</view>
        <view class="thread-body">
          <view class="thread-meta">
            <text class="thread-name" :class="{ 'is-host': comment.host }">{{ comment.anonymousName }}</text>
            <text v-if="comment.mine" class="thread-mine">我</text>
            <text class="thread-time">{{ timeAgo(comment.createdAt) }}</text>
            <button v-if="!comment.mine" class="thread-report" @click.stop="chooseReason(comment)">举报</button>
          </view>
          <text class="thread-text"><text v-if="comment.replyToName" class="thread-reply-to">回复 {{ comment.replyToName }}：</text>{{ comment.content }}</text>
        </view>
      </view>
    </view>

    <view v-if="!post" class="ul-panel ul-state"><view class="ul-state-symbol"><RecruitmentIcon :name="loading ? 'clock' : 'refresh'" /></view><text class="ul-state-title">{{ loading ? '正在加载' : '帖子不存在或已下架' }}</text><text class="ul-muted">{{ loading ? '' : '可能已被删除或下架。' }}</text><button v-if="!loading" class="ul-secondary" @click="load">重新加载</button></view>

    <view v-if="post" class="composer-space" />
    <view v-if="post" class="composer">
      <view v-if="replyTarget" class="composer-reply"><text>回复 {{ replyTarget.anonymousName }}</text><button class="composer-cancel" @click="replyTarget = null">取消</button></view>
      <view class="composer-row">
        <input v-model="draft" class="composer-input" maxlength="500" confirm-type="send" aria-label="匿名回复" :placeholder="replyTarget ? `匿名回复 ${replyTarget.anonymousName}` : '匿名回复，友善发言'" @confirm="send">
        <button class="composer-send" :disabled="sending || !draft.trim()" @click="send">发送</button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { commentTreehole, getTreeholePost, hugTreehole, listTreeholeComments, reportReasons, reportTreehole, reportTreeholeComment, timeAgo, unhugTreehole, type TreeholeComment, type TreeholePost } from '@/api/treehole'
import { ensureCampus } from '@/pages/buddy/guard'
import AnonAvatar from '@/components/AnonAvatar.vue'
const post = ref<TreeholePost | null>(null)
const comments = ref<TreeholeComment[]>([])
const loading = ref(true)
const draft = ref('')
const sending = ref(false)
const replyTarget = ref<TreeholeComment | null>(null)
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
    const [detail, thread] = await Promise.all([getTreeholePost(id), listTreeholeComments(id)])
    post.value = detail
    comments.value = thread
  }
  catch (error) { post.value = null; console.error(error) }
  finally { loading.value = false }
}
function startReply(comment: TreeholeComment) {
  if (comment.mine) return
  replyTarget.value = comment
}
async function send() {
  const content = draft.value.trim()
  if (!content || sending.value) return
  sending.value = true
  try {
    const created = await commentTreehole(id, content, replyTarget.value?.id ?? null)
    comments.value = [...comments.value, created]
    if (post.value) post.value = { ...post.value, commentCount: post.value.commentCount + 1 }
    draft.value = ''
    replyTarget.value = null
    uni.showToast({ title: `已以「${created.anonymousName}」身份回复`, icon: 'none' })
  } catch (error) { console.error(error) }
  finally { sending.value = false }
}
async function toggleHug() {
  if (!post.value) return
  try { post.value = post.value.huggedByMe ? await unhugTreehole(id) : await hugTreehole(id) }
  catch (error) { console.error(error) }
}
/** 不传 comment 举报帖子本身；传入则举报这条回复。 */
function chooseReason(comment?: TreeholeComment) {
  uni.showActionSheet({
    itemList: reportReasons,
    success: ({ tapIndex }) => confirmReport(reportReasons[tapIndex], comment),
  })
}
function confirmReport(reason: string, comment?: TreeholeComment) {
  const target = comment ? `「${comment.anonymousName}」的这条回复` : '这条匿名帖子'
  uni.showModal({
    title: comment ? '举报这条回复' : '举报这条树洞',
    content: `将以「${reason}」举报${target}，管理后台可溯源处理。确认举报？`,
    confirmText: '确认举报',
    confirmColor: '#bc6670',
    success: async ({ confirm }) => {
      if (!confirm) return
      try {
        if (comment) await reportTreeholeComment(comment.id, reason)
        else await reportTreehole(id, reason)
        uni.showToast({ title: '已提交举报，等待处理', icon: 'none' })
      } catch (error) { console.error(error) }
    },
  })
}
</script>

<style scoped src="./treehole-base.css"></style>
<style scoped src="./treehole-ui.css"></style>

<style scoped src="../../components/refined-mobile.css"></style>
<style scoped>
.thread { display: grid; gap: 12px; }
.thread-head { display: grid; gap: 3px; }
.thread-empty { padding: 14px 0; color: var(--rf-muted); font-size: 13px; text-align: center; }
.thread-item { display: grid; grid-template-columns: 34px minmax(0, 1fr); gap: 10px; padding-top: 12px; border-top: 1px solid var(--rf-line); }
.thread-avatar { display: grid; place-items: center; width: 34px; height: 34px; border-radius: 11px; color: var(--rf-muted); background: var(--rf-soft); font-size: 13px; font-weight: 750; }
.thread-avatar.is-host { color: #fff; background: var(--rf-accent); }
.thread-body { display: grid; gap: 4px; min-width: 0; }
.thread-meta { display: flex; align-items: center; gap: 6px; }
.thread-name { color: var(--rf-ink); font-size: 13px; font-weight: 700; }
.thread-name.is-host { color: var(--rf-accent); }
.thread-report { margin: 0 0 0 8px; padding: 0 2px; min-height: 28px; border: 0; background: transparent; color: var(--rf-muted); font-size: 12px; line-height: 28px; }
.thread-report::after { border: none; }
.thread-mine { padding: 0 6px; border-radius: 5px; color: #2f6b52; background: #dcefe4; font-size: 10px; }
.thread-time { margin-left: auto; color: var(--rf-muted); font-size: 11px; }
.thread-text { color: #40394a; font-size: 14px; line-height: 1.7; overflow-wrap: anywhere; }
.thread-reply-to { color: var(--rf-accent); font-weight: 650; }
.composer-space { height: 76px; }
.composer { position: fixed; left: 0; right: 0; bottom: 0; z-index: 10; display: grid; gap: 6px; padding: 9px max(14px, calc((100% - 760px) / 2)) calc(9px + env(safe-area-inset-bottom, 0px)); border-top: 1px solid #ebe3ee; background: var(--rf-surface); box-shadow: 0 -4px 14px var(--rf-ink)12; }
.composer-reply { display: flex; align-items: center; justify-content: space-between; color: var(--rf-accent); font-size: 12px; }
.composer-cancel { margin: 0; padding: 0 6px; color: var(--rf-muted); background: transparent; font-size: 12px; line-height: 24px; }
.composer-cancel::after, .composer-send::after { border: 0; }
.composer-row { display: flex; gap: 8px; }
.composer-input { flex: 1; min-width: 0; height: 40px; padding: 0 12px; border: 1px solid var(--rf-line); border-radius: 12px; background: #fff; font-size: 14px; }
.composer-send { flex-shrink: 0; min-width: 64px; height: 40px; margin: 0; border-radius: 12px; color: #fff; background: var(--rf-accent); font-size: 14px; font-weight: 700; line-height: 40px; }
.composer-send[disabled] { opacity: .5; }
</style>
