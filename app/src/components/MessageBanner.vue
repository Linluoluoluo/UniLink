<template>
  <view v-if="chat.banner" class="message-banner" role="alert" @click="open">
    <view class="banner-dot" aria-hidden="true" />
    <view class="banner-copy">
      <text class="banner-name">{{ chat.banner.nickname }}</text>
      <text class="banner-preview">{{ chat.banner.preview }}</text>
    </view>
    <text class="banner-close" aria-label="关闭提醒" @click.stop="chat.dismissBanner()">×</text>
  </view>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted } from 'vue'
import { useChatStore } from '@/stores/chat'

const chat = useChatStore()
let release: (() => void) | undefined

function open() {
  const current = chat.banner
  if (!current) return
  chat.dismissBanner()
  uni.navigateTo({ url: `/pages/chat/room?conversationId=${current.conversationId}` })
}

onMounted(() => { release = chat.registerBannerHost() })
onUnmounted(() => release?.())
</script>

<style scoped>
.message-banner { position: fixed; top: calc(10px + env(safe-area-inset-top)); left: 50%; z-index: 950; display: flex; align-items: center; gap: 10px; width: min(460px, calc(100% - 24px)); box-sizing: border-box; padding: 12px 14px; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 16px; background: var(--ul-surface, #fff); box-shadow: 0 10px 28px rgba(20, 40, 30, .16); transform: translateX(-50%); cursor: pointer; }
.banner-dot { flex: none; width: 9px; height: 9px; border-radius: 50%; background: var(--ul-coral, #eb745f); }
.banner-copy { display: flex; flex: 1; flex-direction: column; min-width: 0; }
.banner-name { font-size: 13px; font-weight: 700; color: var(--ul-text, #17251e); }
.banner-preview { overflow: hidden; color: var(--ul-text-soft, #627168); font-size: 13px; white-space: nowrap; text-overflow: ellipsis; }
.banner-close { flex: none; padding: 0 4px; color: var(--ul-text-soft, #627168); font-size: 20px; line-height: 1; }
</style>
