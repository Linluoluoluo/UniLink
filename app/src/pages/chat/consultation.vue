<template><view class="page ul-page"><ConsultationCard v-if="id" :conversation-id="id" :me-id="me" /><button class="ul-primary" @click="open">打开咨询消息</button></view></template>
<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import ConsultationCard from '@/components/ConsultationCard.vue'
import { useUserStore } from '@/stores/user'
const id = ref(''), me = String(useUserStore().me?.id || '')
function open() { uni.navigateTo({ url: `/pages/chat/room?conversationId=${id.value}` }) }
onLoad(o => { id.value = o?.id || '' })
</script><style scoped>@import '../buddy/buddy-ui.css';</style>
