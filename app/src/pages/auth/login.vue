<template>
  <view class="page">
    <view class="title-area">
      <text class="app-name">UniLink</text>
      <text class="app-desc">校园社交交友平台</text>
    </view>
    <view class="form">
      <input v-model="email" class="input" placeholder="邮箱">
      <view v-if="savedMailbox && savedMailbox.email === email" class="mailbox-card">
        <text>内网收件箱：{{ savedMailbox.inboxUrl }}</text>
        <text>用户名：{{ savedMailbox.username }}</text>
        <text>密码：{{ savedMailbox.password }}</text>
        <button class="sub-btn" @click="copyInboxUrl">复制收件箱地址</button>
      </view>
      <view class="code-row">
        <input v-model="code" class="input code-input" placeholder="验证码">
        <button class="sub-btn" :disabled="countdown > 0 || sending" @click="onSendCode">
          {{ countdown > 0 ? `${countdown}s` : '发送验证码' }}
        </button>
      </view>
      <button class="primary-btn" :disabled="loading" @click="onLogin">登录</button>
      <view class="links">
        <text class="link" @click="goRegister">没有账号？去注册</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { sendCode, type DemoMailbox } from '@/api/auth'
import { useUserStore } from '@/stores/user'

const email = ref('')
const savedMailbox = uni.getStorageSync('unilink-demo-mailbox') as DemoMailbox | null
const code = ref('')
const loading = ref(false)
const sending = ref(false)
const countdown = ref(0)
let timer: ReturnType<typeof setInterval> | null = null

function copyInboxUrl() {
  if (savedMailbox) {
    uni.setClipboardData({ data: savedMailbox.inboxUrl })
  }
}

async function onSendCode() {
  if (!email.value) {
    uni.showToast({ title: '请输入邮箱', icon: 'none' })
    return
  }
  sending.value = true
  try {
    const result = await sendCode(email.value, 'login')
    if (result.devCode) {
      uni.showToast({ title: `开发模式验证码：${result.devCode}`, icon: 'none', duration: 5000 })
    } else {
      uni.showToast({ title: '验证码已发送', icon: 'none' })
    }
    startCountdown()
  } catch (e) {
    console.error(e)
  } finally {
    sending.value = false
  }
}

function startCountdown() {
  countdown.value = 60
  if (timer) {
    clearInterval(timer)
  }
  timer = setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0 && timer) {
      clearInterval(timer)
      timer = null
    }
  }, 1000)
}

async function onLogin() {
  if (!email.value || !code.value) {
    uni.showToast({ title: '请输入邮箱与验证码', icon: 'none' })
    return
  }
  loading.value = true
  try {
    const store = useUserStore()
    await store.login(email.value, code.value)
    uni.showToast({ title: '登录成功', icon: 'none' })
    if (store.me?.authStatus === 'approved') {
      uni.reLaunch({ url: '/pages/index/index' })
    } else {
      uni.reLaunch({ url: '/pages/auth/guide' })
    }
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
}

function goRegister() {
  uni.navigateTo({ url: '/pages/auth/register' })
}
</script>

<style scoped>
.title-area {
  display: flex;
  flex-direction: column;
  align-items: center;
  margin-top: 120rpx;
  margin-bottom: 80rpx;
}

.app-name {
  font-size: 56rpx;
  font-weight: bold;
  color: var(--ul-primary, #247258);
}

.app-desc {
  margin-top: 12rpx;
  font-size: 26rpx;
  color: var(--ul-text-soft, #627168);
}

.form {
  width: 100%;
}

.code-row {
  display: flex;
  align-items: center;
  margin-top: 24rpx;
}
.mailbox-card {
  display: flex;
  flex-direction: column;
  gap: 10rpx;
  margin: 20rpx 0;
  padding: 24rpx;
  border: 1px solid #cce2d5;
  border-radius: 20rpx;
  background: var(--ul-primary-soft, #dcefe4);
  overflow-wrap: anywhere;
}

.code-input {
  flex: 1;
}

.code-row .sub-btn {
  margin-left: 20rpx;
}

.links {
  display: flex;
  justify-content: center;
  margin-top: 32rpx;
}
</style>
