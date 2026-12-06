<template>
  <view class="treehole-tab">
    <view class="hole-toolbar">
      <t-segmented :value="sort" :options="treeholeSorts" block @change="onSortChange" />
      <scroll-view scroll-x class="hole-topics" aria-label="话题筛选">
        <view class="hole-topic-row">
          <t-tag :variant="topic ? 'outline' : 'dark'" :theme="topic ? 'default' : 'primary'" shape="round" @click="changeTopic('')">全部</t-tag>
          <t-tag v-for="item in treeholeTopics" :key="item" :variant="topic === item ? 'dark' : 'outline'" :theme="topic === item ? 'primary' : 'default'" shape="round" @click="changeTopic(item)">#{{ item }}</t-tag>
        </view>
      </scroll-view>
      <text class="td-muted hole-count">{{ total }} 条 · 前台不显示真实身份</text>
    </view>

    <view v-if="loadError" class="td-block">
      <t-empty icon="error-circle" description="暂时没加载出来，请重试" />
      <view class="td-actions"><t-button variant="outline" @click="load(false)">重新加载</t-button></view>
    </view>
    <view v-else class="treehole-feed">
      <view v-for="post in posts" :key="post.id" class="hole-card" @click="open(post.id)">
        <view class="hole-card-head">
          <AnonAvatar :seed="post.anonymousNickname" :size="40" />
          <view class="hole-card-who">
            <text class="hole-card-name">{{ post.anonymousNickname }}</text>
            <text class="td-muted">{{ timeAgo(post.createdAt) }}</text>
          </view>
          <t-tag v-if="post.topic" size="small" variant="light" theme="primary">#{{ post.topic }}</t-tag>
        </view>
        <text v-if="post.content" class="hole-card-content">{{ post.content }}</text>
        <HoleImages :images="post.images" layout="feed" />
        <view class="hole-card-actions" @click.stop>
          <t-button size="small" variant="text" :theme="post.huggedByMe ? 'danger' : 'default'" :icon="post.huggedByMe ? 'heart-filled' : 'heart'" @click="toggleHug(post)">抱抱 {{ post.hugCount }}</t-button>
          <t-button size="small" variant="text" icon="chat" @click="open(post.id)">{{ post.commentCount ? `${post.commentCount} 条回复` : '回复' }}</t-button>
        </view>
      </view>
    </view>
    <t-empty v-if="!posts.length && !loading && !loadError" icon="chat-bubble" :description="topic ? `#${topic} 下还没有帖子` : '树洞里还没有帖子'" />
    <view v-if="posts.length < total && !loadError" class="td-actions"><t-button variant="outline" :loading="loading" @click="load(true)">加载更多</t-button></view>
    <view v-if="loading" class="td-loading"><t-loading theme="dots" /></view>
    <t-fab icon="edit" text="说出心事" custom-style="right: 16px; bottom: calc(72px + env(safe-area-inset-bottom, 0px));" @click="publish" />
  </view>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import AnonAvatar from '@/components/AnonAvatar.vue'
import HoleImages from '@/components/HoleImages.vue'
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
function onSortChange(context: { value: string | number }) {
  const next = treeholeSorts.find(item => item.value === context.value)?.value
  if (next) changeSort(next)
}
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

<style scoped>
.treehole-tab { display: flex; flex-direction: column; padding-bottom: 72px; }
.hole-toolbar { display: flex; flex-direction: column; gap: 12px; padding: 12px 16px 4px; }
.hole-topics { width: 100%; white-space: nowrap; scrollbar-width: none; }
.hole-topics ::-webkit-scrollbar { display: none; width: 0; height: 0; }
.hole-topic-row { display: inline-flex; gap: 8px; }
.hole-count { display: block; }
.treehole-feed { display: flex; flex-direction: column; gap: 12px; padding: 8px 16px 0; }
.hole-card { padding: 16px 16px 4px; border-radius: var(--td-radius-large); background: var(--td-bg-color-container); }
.hole-card-head { display: flex; align-items: center; gap: 12px; }
.hole-card-who { display: flex; flex: 1; flex-direction: column; min-width: 0; gap: 2px; }
.hole-card-name { color: var(--td-text-color-primary); font: var(--td-font-title-small); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.hole-card-content { display: -webkit-box; margin-top: 12px; overflow: hidden; color: var(--td-text-color-primary); font: var(--td-font-body-large); white-space: pre-wrap; overflow-wrap: anywhere; -webkit-box-orient: vertical; -webkit-line-clamp: 4; }
.hole-card-actions { display: flex; justify-content: flex-end; gap: 4px; margin-top: 8px; border-top: 1px solid var(--td-component-stroke); }
</style>
