<template>
  <view class="page">
    <view class="form">
      <input v-model="email" class="input" placeholder="邮箱">
      <view class="code-row">
        <input v-model="code" class="input code-input" placeholder="验证码">
        <button class="sub-btn" :disabled="countdown > 0 || sending" @click="onSendCode">
          {{ countdown > 0 ? `${countdown}s` : '发送验证码' }}
        </button>
      </view>
      <input v-model="nickname" class="input top-gap" placeholder="昵称（前台展示）">
      <input v-model="realName" class="input top-gap" placeholder="真实姓名">
      <text class="hint">真实姓名仅用于后台实名记录与审核，前台任何页面不可见、不可改</text>
      <button class="primary-btn" :disabled="loading" @click="onRegister">注册并登录</button>
      <view class="links">
        <text class="link" @click="goLogin">已有账号？去登录</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { sendCode } from '@/api/auth'
import { useUserStore } from '@/stores/user'

const email = ref('')
const code = ref('')
const nickname = ref('')
const realName = ref('')
const loading = ref(false)
const sending = ref(false)
const countdown = ref(0)
let timer: ReturnType<typeof setInterval> | null = null

async function onSendCode() {
  if (!email.value) {
    uni.showToast({ title: '请输入邮箱', icon: 'none' })
    return
  }
  sending.value = true
  try {
    const result = await sendCode(email.value, 'register')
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

async function onRegister() {
  if (!email.value || !code.value || !nickname.value || !realName.value) {
    uni.showToast({ title: '请填写全部字段', icon: 'none' })
    return
  }
  loading.value = true
  try {
    const store = useUserStore()
    await store.register(email.value, code.value, nickname.value, realName.value)
    uni.showToast({ title: '注册成功', icon: 'none' })
    uni.reLaunch({ url: '/pages/auth/guide' })
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
}

function goLogin() {
  uni.reLaunch({ url: '/pages/auth/login' })
}
</script>

<style scoped>
.form {
  width: 100%;
  margin-top: 60rpx;
}

.top-gap {
  margin-top: 24rpx;
}

.hint {
  display: block;
  margin-top: 16rpx;
  font-size: 22rpx;
  color: #a08c5c;
}

.code-row {
  display: flex;
  align-items: center;
  margin-top: 24rpx;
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
