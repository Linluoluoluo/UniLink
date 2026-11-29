<template>
  <view class="page refined-page rf-chat ul-page">
    <view class="ul-page-header">
      <view>
        <text class="ul-title">黑名单</text>
        <text class="ul-subtitle">拉黑会自动解除好友。移出后不会恢复好友，需要重新申请。</text>
      </view>
    </view>
    <view v-if="!items.length && !loading" class="ul-panel ul-state">
      <text class="ul-state-title">黑名单是空的</text>
    </view>
    <view v-for="item in items" :key="item.id" class="ul-panel row">
      <view class="person"><text class="ul-avatar">{{ initial(item.nickname) }}</text><text class="name">{{ item.nickname }}</text></view>
      <button class="ul-secondary" :disabled="busy" @click="remove(item)">移出黑名单</button>
    </view>
    <button v-if="items.length < total" class="ul-secondary" :disabled="loading" @click="load(true)">加载更多</button>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { listBlocks, unblockUser, type BlockItem } from '@/api/chat'
import { ensureCampus } from '../buddy/guard'

const items = ref<BlockItem[]>([])
const loading = ref(false)
const busy = ref(false)
const total = ref(0)
let page = 0

function initial(name: string) { return Array.from(name)[0] || '同' }

async function load(more = false) {
  const nextPage = more ? page + 1 : 1
  loading.value = true
  try {
    const result = await listBlocks(nextPage)
    items.value = more ? [...items.value, ...result.items] : result.items
    total.value = result.total
    page = nextPage
  } catch (error) {
    console.error(error)
  } finally {
    loading.value = false
  }
}

function remove(item: BlockItem) {
  uni.showModal({
    title: '移出黑名单',
    content: `确定把${item.nickname}移出黑名单吗？移出后可以重新发消息，好友关系不会自动恢复。`,
    success: async (result) => {
      if (!result.confirm) return
      busy.value = true
      try {
        await unblockUser(item.userId)
        uni.showToast({ title: '已移出，好友关系不会自动恢复', icon: 'none' })
        await load(false)
      } catch (error) {
        console.error(error)
      } finally {
        busy.value = false
      }
    },
  })
}

onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  await load(false)
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.row { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.person { display: flex; align-items: center; gap: 10px; }
.name { font-weight: 700; }
.row .ul-secondary { min-height: 36px; padding: 0 12px; font-size: 12px; }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
