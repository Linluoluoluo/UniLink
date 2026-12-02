<template>
  <view class="novo-shell">
    <view class="novo-header">
      <view class="novo-wordmark" @click="goBack">
        <text class="novo-wordmark-serif">Uni</text>
        <text class="novo-wordmark-sans">Link</text>
      </view>
    </view>

    <view class="novo-main">
      <view class="novo-container">
        <text class="novo-title novo-title--tight">重置密码</text>
        <view class="novo-back-link" @click="goBack">
          <RecruitmentIcon name="back" /><text>返回登录/注册</text>
        </view>

        <view class="novo-stack novo-stack--lg">
          <view class="novo-field">
            <text class="novo-label">账号邮箱</text>
            <view class="novo-input-wrap">
              <input
                v-model="email"
                class="novo-input"
                placeholder="输入注册邮箱地址"
              >
            </view>
          </view>

          <view class="novo-field">
            <text class="novo-label">邮箱验证码</text>
            <view class="novo-code-row">
              <view class="novo-input-wrap" style="flex: 1">
                <input
                  v-model="code"
                  class="novo-input"
                  maxlength="6"
                  placeholder="6 位数字验证码"
                >
              </view>
              <button
                type="button"
                class="novo-code-btn"
                :disabled="countdown > 0 || sending"
                @click="onSendCode"
              >
                {{ sending ? '发送中…' : countdown > 0 ? `${countdown}s 后重试` : '获取验证码' }}
              </button>
            </view>
          </view>

          <view class="novo-field">
            <text class="novo-label">设置新密码</text>
            <view class="novo-input-wrap">
              <input
                v-model="newPassword"
                class="novo-input novo-input--with-icon"
                :password="!showPassword"
                maxlength="64"
                placeholder="至少 6 位字符"
                @confirm="onSubmit"
              >
              <view class="novo-eye-btn" @click="showPassword = !showPassword">
                <svg
                  v-if="showPassword"
                  width="16"
                  height="16"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.9"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                >
                  <path d="M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49" />
                  <path d="M14.084 14.158a3 3 0 0 1-4.242-4.242" />
                  <path d="M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143" />
                  <path d="m2 2 20 20" />
                </svg>
                <svg
                  v-else
                  width="16"
                  height="16"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.9"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                >
                  <path d="M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0" />
                  <circle cx="12" cy="12" r="3" />
                </svg>
              </view>
            </view>
          </view>

          <view class="novo-field">
            <text class="novo-label">确认新密码</text>
            <view class="novo-input-wrap">
              <input
                v-model="confirmPassword"
                class="novo-input"
                :password="!showPassword"
                maxlength="64"
                placeholder="再次输入新密码"
                @confirm="onSubmit"
              >
            </view>
          </view>

          <button
            type="button"
            class="novo-btn-primary"
            :disabled="submitting || !canSubmit"
            @click="onSubmit"
          >
            {{ submitting ? '正在重置…' : '重置密码并继续' }}
          </button>
        </view>
      </view>
    </view>

    <view class="novo-footer">
      <text>© 2026 UniLink.</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { routeAfterAuth, sendCode } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { useCodeCountdown } from '@/utils/countdown'

const email = ref('')
const code = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const showPassword = ref(false)
const sending = ref(false)
const submitting = ref(false)

const { countdown, start, syncFromError } = useCodeCountdown('login', () => email.value)

const canSubmit = computed(() =>
  Boolean(
    email.value.trim() &&
      code.value.trim().length === 6 &&
      newPassword.value.length >= 6 &&
      confirmPassword.value.length >= 6,
  ),
)

onLoad((options) => {
  const initialEmail = typeof options?.email === 'string' ? decodeURIComponent(options.email) : ''
  if (initialEmail) {
    email.value = initialEmail
  }
})

async function onSendCode() {
  const target = email.value.trim()
  if (!target) {
    uni.showToast({ title: '请输入注册邮箱', icon: 'none' })
    return
  }
  sending.value = true
  try {
    const res = await sendCode(target, 'login')
    start(60)
    if (res.devCode) {
      uni.showToast({ title: `测试验证码：${res.devCode}`, icon: 'none', duration: 5000 })
    } else {
      uni.showToast({ title: '验证码已发送至邮箱', icon: 'none' })
    }
  } catch (err) {
    syncFromError(err)
  } finally {
    sending.value = false
  }
}

async function onSubmit() {
  const target = email.value.trim()
  if (!target) {
    uni.showToast({ title: '请输入注册邮箱', icon: 'none' })
    return
  }
  if (code.value.trim().length !== 6) {
    uni.showToast({ title: '请输入 6 位验证码', icon: 'none' })
    return
  }
  if (newPassword.value.length < 6) {
    uni.showToast({ title: '密码至少需要 6 位', icon: 'none' })
    return
  }
  if (newPassword.value !== confirmPassword.value) {
    uni.showToast({ title: '两次输入的密码不一致', icon: 'none' })
    return
  }
  const store = useUserStore()
  submitting.value = true
  try {
    await store.resetPassword(target, code.value.trim(), newPassword.value)
    uni.showToast({ title: '密码已重置', icon: 'none' })
    routeAfterAuth(store.me)
  } catch (err) {
    console.error(err)
  } finally {
    submitting.value = false
  }
}

function goBack() {
  if (getCurrentPages().length > 1) {
    uni.navigateBack()
  } else {
    uni.reLaunch({ url: '/pages/auth/login' })
  }
}
</script>

<style scoped>
@import './novo-auth.css';
</style>
