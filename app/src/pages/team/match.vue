<template>
  <view class="redirect-layout">
    <text>正在打开匹配推荐…</text>
  </view>
</template>

<script setup lang="ts">
import { onLoad } from '@dcloudio/uni-app'

onLoad(() => uni.redirectTo({ url: '/pages/team/list?view=matching' }))
</script>
