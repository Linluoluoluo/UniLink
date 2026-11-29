<template>
  <view class="page refined-page rf-plum rf-auth">
    <view class="rf-title-block"><view class="rf-brand"><text class="rf-brand-mark">U</text><text>UniLink</text></view><text class="rf-title">校园身份认证</text></view>
    <view v-if="me" class="welcome ul-panel rf-stack">
      <text class="welcome-title">欢迎，{{ me.nickname }}</text>
      <text v-if="status === 'pending'" class="welcome-desc">学生证审核中</text>
      <text v-else class="welcome-desc">完成校园身份认证后即可使用全部功能</text>
    </view>
    <view class="cards">
      <button v-if="!demoMode" class="card" :disabled="status === 'pending'" @click="goEmailVerify">
        <text class="card-title">校园邮箱认证</text>
        <text class="card-desc">使用本校校园邮箱接收验证码，立即完成认证</text>
      </button>
      <button class="card" :disabled="status === 'pending'" @click="goManualVerify">
        <text class="card-title">学生证人工认证</text>
        <text class="card-desc">上传学生证照片，由管理员审核</text>
      </button>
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
  color: var(--ul-text, #17251e);
}

.welcome-desc {
  margin-top: 16rpx;
  font-size: 26rpx;
  color: var(--ul-text-soft, #627168);
}

.cards {
  width: 100%;
}

.card {
  display: flex;
  flex-direction: column;
  position: relative;
  overflow: hidden;
  background-color: var(--ul-surface, #ffffff);
  border: 1px solid var(--ul-border, #e1e7e2);
  border-radius: 24rpx;
  padding: 36rpx;
  margin-bottom: 24rpx;
  box-shadow: 0 12rpx 30rpx rgba(35, 68, 54, 0.05);
}

.card::before {
  content: '';
  position: absolute;
  top: 24rpx;
  bottom: 24rpx;
  left: 0;
  width: 6rpx;
  border-radius: 0 6rpx 6rpx 0;
  background: var(--ul-blue, #4d83d1);
}

.card:nth-child(2)::before {
  background: var(--ul-coral, #eb745f);
}

.card.disabled {
  opacity: 0.5;
}

.card-title {
  font-size: 32rpx;
  font-weight: bold;
  color: var(--ul-text, #17251e);
}

.card-desc {
  margin-top: 12rpx;
  font-size: 24rpx;
  color: var(--ul-text-soft, #627168);
}
</style>

<style scoped src="../../components/refined-mobile.css"></style>
