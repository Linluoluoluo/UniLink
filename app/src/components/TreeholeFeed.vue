<template>
  <view class="treehole-tab rf-plum">
    <view class="hole-header">
      <view class="rf-title-block"><text class="ul-section-title">同校匿名交流</text><text class="rf-muted">{{ total }} 条 · 前台永不显示真实身份</text></view>
      <button class="ul-primary publish-btn" @click="publish"><text>＋</text> 说出心事</button>
    </view>
    <view class="hole-sorts" aria-label="排序方式">
      <button v-for="item in treeholeSorts" :key="item.value" class="hole-sort" :aria-pressed="sort === item.value" @click="changeSort(item.value)">{{ item.label }}</button>
    </view>
    <scroll-view scroll-x class="hole-topics" aria-label="话题筛选">
      <view class="hole-topic-row">
        <button class="hole-topic" :aria-pressed="!topic" @click="changeTopic('')">全部</button>
        <button v-for="item in treeholeTopics" :key="item" class="hole-topic" :aria-pressed="topic === item" @click="changeTopic(item)">#{{ item }}</button>
      </view>
    </scroll-view>
    <view v-if="loadError" class="ul-panel ul-state"><view class="ul-state-symbol"><RecruitmentIcon name="refresh" /></view><text class="ul-state-title">暂时没加载出来</text><text class="ul-muted">请重试，或稍后再来看看。</text><button class="ul-secondary" @click="load(false)">重新加载</button></view>
    <view v-else class="treehole-feed">
      <view v-for="post in posts" :key="post.id" class="ul-panel treehole-card" @click="open(post.id)">
        <view class="treehole-head">
          <AnonAvatar class="treehole-avatar" :seed="post.anonymousNickname" />
          <view class="treehole-who"><text class="treehole-nickname">{{ post.anonymousNickname }}</text><text class="ul-muted">{{ timeAgo(post.createdAt) }}</text></view>
          <text v-if="post.topic" class="hole-topic-tag">#{{ post.topic }}</text>
        </view>
        <text class="treehole-content hole-clamp">{{ post.content }}</text>
        <view class="treehole-footer">
          <button class="hug-pill" :class="{ 'is-hugged': post.huggedByMe }" @click.stop="toggleHug(post)"><RecruitmentIcon name="heart" />抱抱 {{ post.hugCount }}</button>
          <button class="hole-reply" @click.stop="open(post.id)"><RecruitmentIcon name="chat" />{{ post.commentCount ? `${post.commentCount} 条回复` : '来回复' }}</button>
        </view>
      </view>
    </view>
    <view v-if="!posts.length && !loading && !loadError" class="ul-panel ul-state"><view class="ul-state-symbol"><RecruitmentIcon name="leaf" /></view><text class="ul-state-title">{{ topic ? `#${topic} 下还没有心事` : '树洞里还没有心事' }}</text></view>
    <button v-if="posts.length < total && !loadError" class="ul-secondary load-more" :disabled="loading" @click="load(true)">加载更多心事</button>
    <text v-if="loading" class="loading-text">正在倾听树洞…</text>
  </view>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { onMounted, onUnmounted, ref } from 'vue'
import AnonAvatar from '@/components/AnonAvatar.vue'
import { hugTreehole, listTreeholePosts, timeAgo, treeholeSorts, treeholeTopics, unhugTreehole, type TreeholePost, type TreeholeSort } from '@/api/treehole'

const posts = ref<TreeholePost[]>([])
const loading = ref(false)
const loadError = ref(false)
const total = ref(0)
const topic = ref('')
const sort = ref<TreeholeSort>('latest')
let page = 0
let revision = 0
let timer: ReturnType<typeof setInterval> | undefined

async function load(more = false) {
  const requestRevision = ++revision
  const nextPage = more ? page + 1 : 1
  loading.value = true
  loadError.value = false
  try {
    const result = await listTreeholePosts(nextPage, topic.value, sort.value)
    if (requestRevision !== revision) return
    posts.value = more ? [...posts.value, ...result.items] : result.items
    total.value = Number(result.total)
    page = nextPage
  } catch (error) {
    if (requestRevision === revision) loadError.value = true
    console.error(error)
  } finally {
    if (requestRevision === revision) loading.value = false
  }
}
function changeTopic(value: string) { topic.value = value; void load(false) }
function changeSort(value: TreeholeSort) { sort.value = value; void load(false) }
async function toggleHug(post: TreeholePost) {
  try {
    const updated = post.huggedByMe ? await unhugTreehole(post.id) : await hugTreehole(post.id)
    const index = posts.value.findIndex(item => item.id === post.id)
    if (index >= 0) posts.value[index] = updated
  } catch (error) { console.error(error) }
}
function publish() { uni.navigateTo({ url: '/pages/treehole/create' }) }
function open(id: string) { uni.navigateTo({ url: `/pages/treehole/detail?id=${id}` }) }

onMounted(() => {
  void load(false)
  timer = setInterval(() => { if (!loading.value) void load(false) }, 60000)
})
onUnmounted(() => { if (timer) clearInterval(timer) })

defineExpose({ reload: () => load(false) })
</script>

<style scoped src="../pages/treehole/treehole-base.css"></style>
<style scoped src="../pages/treehole/treehole-ui.css"></style>
<style scoped src="./refined-mobile.css"></style>
<style scoped>
.treehole-tab { display: flex; flex-direction: column; gap: 10px; width: 100%; }
.hole-header { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.treehole-who { flex: 1; min-width: 0; }
.hole-sorts { display: flex; gap: 4px; padding: 4px; border-radius: 13px; background: var(--rf-line); }
.hole-sort { flex: 1; min-height: 36px; margin: 0; padding: 0; border-radius: 10px; color: var(--rf-muted); background: transparent; font-size: 13px; line-height: 36px; }
.hole-sort[aria-pressed="true"] { color: var(--rf-ink); background: var(--rf-surface); font-weight: 750;  }
.hole-sort::after, .hole-topic::after, .hole-reply::after { border: 0; }
.hole-topics { width: 100%; white-space: nowrap; }
.hole-topic-row { display: inline-flex; gap: 6px; padding-bottom: 2px; }
.hole-topic { flex-shrink: 0; min-height: 32px; margin: 0; padding: 0 12px; border: 1px solid var(--rf-line); border-radius: 999px; color: var(--rf-muted); background: var(--rf-surface); font-size: 12px; line-height: 30px; }
.hole-topic[aria-pressed="true"] { border-color: transparent; color: #fff; background: var(--rf-accent); font-weight: 700; }
.hole-topic-tag { flex-shrink: 0; padding: 2px 8px; border-radius: 7px; color: var(--rf-accent); background: var(--rf-soft); font-size: 11px; font-weight: 700; }
.hole-clamp { display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 4; overflow: hidden; }
.hole-reply { flex-shrink: 0; min-height: 38px; margin: 0; padding: 0 12px; border-radius: 20px; color: var(--rf-accent); background: var(--rf-soft); font-size: 12px; font-weight: 600; line-height: 38px; }
.hole-reply, .hug-pill { display: inline-flex; align-items: center; gap: 5px; line-height: 1.4; }
.hole-topics { scrollbar-width: none; }
.hole-topics ::-webkit-scrollbar { display: none; width: 0; height: 0; }
</style>
