<template>
  <view class="page refined-page rf-plum rf-auth">
    <view class="rf-title-block">
      <view class="rf-brand"><text class="rf-brand-mark">U</text><text>UniLink</text></view>
      <text class="rf-title">校园邮箱认证</text>
    </view>
    <view class="form ul-panel rf-fields">
      <view class="rf-field"><text class="rf-label">校园邮箱</text><input v-model="email" class="input" aria-label="校园邮箱" placeholder="校园邮箱（如 student@a.edu.cn）"></view>
      <text class="rf-label">验证码</text>
      <view class="code-row">
        <input v-model="code" class="input code-input" aria-label="验证码" placeholder="验证码">
        <button class="sub-btn" :disabled="countdown > 0 || sending" @click="onSendCode">
          {{ countdown > 0 ? `${countdown}s` : '发送验证码' }}
        </button>
      </view>
      <text class="hint">仅支持校园邮箱域名白名单内的邮箱，认证通过后绑定本校</text>
      <button class="primary-btn" :disabled="loading" @click="onVerify">提交认证</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { sendCode, verifyCampusEmail } from '@/api/auth'
import { useUserStore } from '@/stores/user'

const email = ref('')
const code = ref('')
const loading = ref(false)
const sending = ref(false)
const countdown = ref(0)
let timer: ReturnType<typeof setInterval> | null = null

async function onSendCode() {
  if (!email.value) {
    uni.showToast({ title: '请输入校园邮箱', icon: 'none' })
    return
  }
  sending.value = true
  try {
    const result = await sendCode(email.value, 'verify')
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

async function onVerify() {
  if (!email.value || !code.value) {
    uni.showToast({ title: '请输入校园邮箱与验证码', icon: 'none' })
    return
  }
  loading.value = true
  try {
    await verifyCampusEmail(email.value, code.value)
    const store = useUserStore()
    await store.fetchMe()
    uni.showToast({ title: '认证成功', icon: 'none' })
    uni.reLaunch({ url: '/pages/index/index' })
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.form {
  width: 100%;
  margin-top: 60rpx;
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

.hint {
  display: block;
  margin-top: 16rpx;
  font-size: 22rpx;
  color: #9b6d16;
}
</style>

<style scoped src="../../components/refined-mobile.css"></style>
