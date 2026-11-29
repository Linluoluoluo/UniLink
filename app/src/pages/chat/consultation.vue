<template>
  <view class="page refined-page rf-chat ul-page">
    <ConsultationCard v-if="meId && id" :conversation-id="id" :me-id="meId" standalone />
    <view v-else class="ul-panel ul-state"><text class="ul-state-title">{{ id ? '正在加载咨询…' : '缺少咨询记录' }}</text></view>
    <view v-if="meId && id" class="rf-dock"><button class="ul-primary" @click="open">打开对话</button></view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import ConsultationCard from '@/components/ConsultationCard.vue'
import { ensureCampus } from '../buddy/guard'

const id = ref('')
const meId = ref('')

function open() { uni.navigateTo({ url: '/pages/chat/room?conversationId=' + encodeURIComponent(id.value) }) }

onLoad(options => { id.value = options?.id || '' })
onShow(async () => {
  try {
    const user = await ensureCampus()
    if (user) meId.value = String(user.id)
  } catch (error) { console.error(error) }
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped src="../../components/refined-mobile.css"></style>
