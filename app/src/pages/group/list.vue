<template>
  <view class="redirect-layout"><text>正在打开群聊…</text></view>
</template>

<script setup lang="ts">
import { onLoad } from '@dcloudio/uni-app'

onLoad(() => uni.redirectTo({ url: '/pages/chat/list?tab=groups' }))
</script>
