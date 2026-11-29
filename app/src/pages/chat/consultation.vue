<template><view class="page refined-page rf-chat ul-page"><view class="rf-title-block"><text class="rf-title">搭子咨询</text></view><ConsultationCard v-if="id" :conversation-id="id" :me-id="me" /><view v-if="id" class="rf-dock"><button class="ul-primary" @click="open">打开对话</button></view></view></template>
<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import ConsultationCard from '@/components/ConsultationCard.vue'
import { useUserStore } from '@/stores/user'
const id = ref(''), me = String(useUserStore().me?.id || '')
function open() { uni.navigateTo({ url: `/pages/chat/room?conversationId=${id.value}` }) }
onLoad(o => { id.value = o?.id || '' })
</script><style scoped>@import '../buddy/buddy-ui.css';</style>

<style scoped src="../../components/refined-mobile.css"></style>
