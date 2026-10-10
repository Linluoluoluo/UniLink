<template>
  <view class="page ul-page">
    <view class="ul-page-header">
      <view>
        <text class="ul-eyebrow">UNILINK · 群聊</text>
        <text class="ul-title">把搭子拉进一个群</text>
        <text class="ul-subtitle">最多 50 人。30 天没人说话的群会折叠，有人发言后再回到这里。</text>
      </view>
      <button class="ul-primary" @click="create">建群</button>
    </view>
    <view v-if="loadError" class="ul-panel ul-state">
      <text class="ul-state-title">群列表暂时没有加载出来</text>
      <button class="ul-secondary" @click="load">重新加载</button>
    </view>
    <view v-else-if="!items.length && !loading" class="ul-panel ul-state">
      <text class="ul-state-symbol">⌂</text>
      <text class="ul-state-title">还没有活跃的群</text>
      <text class="ul-muted">手动选同学，或在搭子局详情里一键建群。</text>
      <button class="ul-primary" @click="create">建一个群</button>
    </view>
    <view v-for="item in items" :key="item.id" class="ul-panel conversation" @click="openRoom(item.id)">
      <view class="ul-row">
        <view class="person">
          <text class="ul-avatar">{{ initial(item.name) }}</text>
          <view>
            <text class="name">{{ item.name }}</text>
            <text class="ul-muted preview">{{ item.lastContent || '还没有消息' }}</text>
          </view>
        </view>
        <text class="ul-tag ul-tag--gray">{{ item.memberCount }}/{{ item.memberLimit }}</text>
      </view>
    </view>
    <view v-if="dormant.length" class="ul-panel dormant">
      <button class="ul-secondary" @click="folded = !folded">{{ folded ? '展开' : '收起' }}休眠的群 · {{ dormant.length }}</button>
      <view v-if="!folded">
        <view v-for="item in dormant" :key="item.id" class="dormant-row" @click="openRoom(item.id)">
          <text class="name">{{ item.name }}</text>
          <text class="ul-muted">发言后回到活跃列表</text>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { listGroups, type GroupItem } from '@/api/group'
import { ensureCampus } from '../buddy/guard'

const items = ref<GroupItem[]>([])
const dormant = ref<GroupItem[]>([])
const loading = ref(false)
const loadError = ref(false)
const folded = ref(true)

function initial(name: string) { return Array.from(name)[0] || '群' }
function create() { uni.navigateTo({ url: '/pages/group/create' }) }
function openRoom(id: string) { uni.navigateTo({ url: `/pages/group/room?id=${id}` }) }

async function load() {
  loading.value = true
  loadError.value = false
  try {
    const [active, sleeping] = await Promise.all([listGroups('active', 1), listGroups('dormant', 1)])
    items.value = active.items
    dormant.value = sleeping.items
  } catch (error) {
    loadError.value = true
    console.error(error)
  } finally {
    loading.value = false
  }
}

onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  await load()
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.conversation, .dormant { display: flex; flex-direction: column; gap: 10px; }
.person { display: flex; align-items: center; gap: 12px; min-width: 0; }
.name { display: block; font-weight: 700; }
.preview { display: block; margin-top: 4px; }
.dormant-row { display: flex; justify-content: space-between; gap: 12px; padding-top: 12px; }
</style>
