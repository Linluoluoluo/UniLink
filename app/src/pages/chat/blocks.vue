<template>
  <view class="td-page">
    <text class="td-section-title">被拉黑的同学不能再给你发私聊，你也不能给对方发。移出后可以重新私聊。</text>
    <t-empty v-if="!items.length && !loading" icon="user-checked" description="黑名单是空的" />
    <t-cell-group v-if="items.length" theme="card">
      <t-cell v-for="item in items" :key="item.id" :title="item.nickname">
        <template #left-icon><t-avatar size="40px" class="block-avatar">{{ initial(item.nickname) }}</t-avatar></template>
        <template #note><t-button size="small" variant="outline" :disabled="busy" @click="remove(item)">移出黑名单</t-button></template>
      </t-cell>
    </t-cell-group>
    <view v-if="items.length < total" class="td-actions"><t-button variant="outline" :loading="loading" @click="load(true)">加载更多</t-button></view>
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
    content: `确定把${item.nickname}移出黑名单吗？移出后双方可以重新私聊。`,
    success: async (result) => {
      if (!result.confirm) return
      busy.value = true
      try {
        await unblockUser(item.userId)
        uni.showToast({ title: '已移出黑名单', icon: 'none' })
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

<style scoped>
.block-avatar { --td-avatar-bg-color: var(--td-brand-color-light); --td-avatar-content-color: var(--td-brand-color); font-weight: 600; }
</style>
