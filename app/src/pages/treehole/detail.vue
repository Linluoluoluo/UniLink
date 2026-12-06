<template>
  <view class="td-page hole-detail">
    <view v-if="post" class="td-card hole-post">
      <view class="hole-post-head">
        <AnonAvatar :seed="post.anonymousNickname" :size="44" />
        <view class="hole-post-who">
          <text class="hole-post-name">{{ post.anonymousNickname }}</text>
          <text class="td-muted">{{ timeAgo(post.createdAt) }} · 匿名发布</text>
        </view>
        <t-tag size="small" variant="light" :theme="post.topic ? 'primary' : 'default'">{{ post.topic ? '#' + post.topic : '树洞' }}</t-tag>
      </view>
      <text v-if="post.content" class="hole-post-content">{{ post.content }}</text>
      <HoleImages :images="post.images" layout="detail" />
      <view class="hole-post-actions">
        <t-button size="small" :variant="post.huggedByMe ? 'base' : 'outline'" :theme="post.huggedByMe ? 'danger' : 'default'" :icon="post.huggedByMe ? 'heart-filled' : 'heart'" shape="round" @click="toggleHug">抱抱 {{ post.hugCount }}</t-button>
        <view class="td-spacer" />
        <t-button size="small" variant="text" icon="error-circle" @click="chooseReason()">举报</t-button>
      </view>
    </view>

    <template v-if="post">
      <text class="td-section-title">回复 {{ comments.length }} · 同一帖内称呼固定：洞主 / 同学A / 同学B…</text>
      <t-empty v-if="!comments.length" icon="chat-bubble" description="还没有回复" />
      <t-cell-group v-else theme="card" class="thread">
        <t-cell v-for="comment in comments" :key="comment.id" align="top" hover @click="startReply(comment)">
          <template #left-icon>
            <t-avatar size="36px" :class="['thread-avatar', { 'is-host': comment.host }]">{{ comment.host ? '洞' : comment.anonymousName.slice(-1) }}</t-avatar>
          </template>
          <template #title>
            <view class="thread-meta">
              <text class="thread-name" :class="{ 'is-host': comment.host }">{{ comment.anonymousName }}</text>
              <t-tag v-if="comment.mine" size="small" variant="light" theme="primary">我</t-tag>
            </view>
          </template>
          <template #description>
            <text class="thread-text"><text v-if="comment.replyToName" class="thread-reply-to">回复 {{ comment.replyToName }}：</text>{{ comment.content }}</text>
          </template>
          <template #note>
            <view class="thread-side" @click.stop>
              <text class="td-muted">{{ timeAgo(comment.createdAt) }}</text>
              <t-button v-if="!comment.mine" size="extra-small" variant="text" @click="chooseReason(comment)">举报</t-button>
            </view>
          </template>
        </t-cell>
      </t-cell-group>
    </template>

    <view v-if="!post" class="td-block">
      <t-loading v-if="loading" theme="dots" text="正在加载" class="td-loading" />
      <template v-else>
        <t-empty icon="error-circle" description="帖子不存在或已下架" />
        <view class="td-actions"><t-button variant="outline" @click="load">重新加载</t-button></view>
      </template>
    </view>

    <view v-if="post" class="composer-space" />
    <view v-if="post" class="composer">
      <view v-if="replyTarget" class="composer-reply">
        <text>回复 {{ replyTarget.anonymousName }}</text>
        <t-button size="extra-small" variant="text" @click="replyTarget = null">取消</t-button>
      </view>
      <view class="composer-row">
        <t-input v-model:value="draft" class="composer-input" :maxlength="500" confirm-type="send" borderless :placeholder="replyTarget ? `匿名回复 ${replyTarget.anonymousName}` : '匿名回复，友善发言'" @enter="send" />
        <t-button theme="primary" size="small" :disabled="sending || !draft.trim()" :loading="sending" @click="send">发送</t-button>
      </view>
    </view>
    <UserCardPopup />
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { commentTreehole, getTreeholePost, hugTreehole, listTreeholeComments, reportReasons, reportTreehole, reportTreeholeComment, timeAgo, unhugTreehole, type TreeholeComment, type TreeholePost } from '@/api/treehole'
import { ensureCampus } from '@/pages/buddy/guard'
import AnonAvatar from '@/components/AnonAvatar.vue'
import HoleImages from '@/components/HoleImages.vue'
import UserCardPopup from '@/components/UserCardPopup.vue'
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

<style scoped>
.hole-detail { padding-bottom: 0; }
.hole-post-head { display: flex; align-items: center; gap: 12px; }
.hole-post-who { display: flex; flex: 1; flex-direction: column; gap: 2px; min-width: 0; }
.hole-post-name { color: var(--td-text-color-primary); font: var(--td-font-title-medium); }
.hole-post-content { display: block; margin-top: 16px; color: var(--td-text-color-primary); font: var(--td-font-body-large); white-space: pre-wrap; overflow-wrap: anywhere; }
.hole-post-actions { display: flex; align-items: center; margin-top: 16px; padding-top: 12px; border-top: 1px solid var(--td-component-stroke); }
.thread { display: block; }
.thread-avatar { --td-avatar-bg-color: var(--td-bg-color-secondarycontainer); --td-avatar-content-color: var(--td-text-color-secondary); font-weight: 600; }
.thread-avatar.is-host { --td-avatar-bg-color: var(--td-brand-color); --td-avatar-content-color: var(--td-text-color-anti); }
.thread-meta { display: flex; align-items: center; gap: 6px; }
.thread-name { color: var(--td-text-color-primary); font: var(--td-font-title-small); }
.thread-name.is-host { color: var(--td-brand-color); }
.thread-text { color: var(--td-text-color-primary); font: var(--td-font-body-medium); overflow-wrap: anywhere; }
.thread-reply-to { color: var(--td-brand-color); }
.thread-side { display: flex; flex-direction: column; align-items: flex-end; gap: 2px; white-space: nowrap; }
.composer-space { height: 72px; }
.composer { position: fixed; left: 0; right: 0; bottom: 0; z-index: 10; box-sizing: border-box; max-width: 720px; margin: 0 auto; padding: 8px 16px calc(8px + env(safe-area-inset-bottom, 0px)); border-top: 1px solid var(--td-component-stroke); background: var(--td-bg-color-container); }
.composer-reply { display: flex; align-items: center; justify-content: space-between; color: var(--td-text-color-secondary); font: var(--td-font-body-small); }
.composer-row { display: flex; align-items: center; gap: 8px; }
.composer-input { flex: 1; border-radius: var(--td-radius-default); background: var(--td-bg-color-secondarycontainer); --td-input-vertical-padding: 8px; }
</style>
