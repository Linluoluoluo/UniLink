<template>
  <view class="page">
    <view v-if="me" class="welcome">
      <text class="welcome-title">欢迎，{{ me.nickname }}</text>
      <text v-if="status === 'pending'" class="welcome-desc">学生证审核中，请耐心等待管理员审核</text>
      <text v-else class="welcome-desc">完成校园身份认证后即可使用全部功能</text>
    </view>
    <view class="cards">
      <view v-if="!demoMode" class="card" :class="{ disabled: status === 'pending' }" @click="goEmailVerify">
        <text class="card-title">校园邮箱认证</text>
        <text class="card-desc">使用本校校园邮箱接收验证码，立即完成认证</text>
      </view>
      <view class="card" :class="{ disabled: status === 'pending' }" @click="goManualVerify">
        <text class="card-title">学生证人工认证</text>
        <text class="card-desc">上传学生证照片，由管理员人工审核（学信网认证简化版）</text>
      </view>
    </view>
    <button class="primary-btn" @click="refresh">刷新状态</button>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import type { AuthUser } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { getToken } from '@/utils/request'

const store = useUserStore()
const demoMode = import.meta.env.VITE_DEMO_MAILPIT === 'true'
const me = ref<AuthUser | null>(null)
const status = computed(() => me.value?.authStatus ?? 'none')

async function refresh() {
  if (!getToken()) {
    uni.reLaunch({ url: '/pages/auth/login' })
    return
  }
  const user = await store.fetchMe()
  if (user.authStatus === 'approved') {
    uni.reLaunch({ url: '/pages/index/index' })
    return
  }
  me.value = user
}

function goEmailVerify() {
  if (status.value === 'pending') {
    return
  }
  uni.navigateTo({ url: '/pages/auth/email-verify' })
}

function goManualVerify() {
  if (status.value === 'pending') {
    return
  }
  uni.navigateTo({ url: '/pages/auth/manual-verify' })
}

refresh().catch((e) => console.error(e))
</script>

<style scoped>
.welcome {
  display: flex;
  flex-direction: column;
  align-items: center;
  margin-top: 60rpx;
  margin-bottom: 40rpx;
}

.welcome-title {
  font-size: 40rpx;
  font-weight: bold;
  color: #333333;
}

.welcome-desc {
  margin-top: 16rpx;
  font-size: 26rpx;
  color: #8a8f99;
}

.cards {
  width: 100%;
}

.card {
  display: flex;
  flex-direction: column;
  background-color: #ffffff;
  border-radius: 20rpx;
  padding: 36rpx;
  margin-bottom: 24rpx;
}

.card.disabled {
  opacity: 0.5;
}

.card-title {
  font-size: 32rpx;
  font-weight: bold;
  color: #333333;
}

.card-desc {
  margin-top: 12rpx;
  font-size: 24rpx;
  color: #8a8f99;
}
</style>
