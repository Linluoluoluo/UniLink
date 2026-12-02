<template>
  <view class="novo-shell">
    <view class="novo-header">
      <view class="novo-wordmark">
        <text class="novo-wordmark-serif">Uni</text>
        <text class="novo-wordmark-sans">Link</text>
      </view>
      <view class="novo-header-action" @click="openLicense('convention')">
        <text>社区公约</text>
      </view>
    </view>

    <view class="novo-main">
      <view class="novo-container">
        <text class="novo-title">登录</text>

        <view class="novo-stack">
          <view class="novo-input-wrap">
            <input
              v-model="email"
              class="novo-input"
              placeholder="邮箱地址"
              @confirm="onSubmit"
            >
          </view>

          <view v-if="mode === 'password'" class="novo-input-wrap">
            <input
              v-model="password"
              class="novo-input novo-input--with-icon"
              :password="!showPassword"
              maxlength="64"
              placeholder="密码"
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

          <view v-else class="novo-code-row">
            <view class="novo-input-wrap" style="flex: 1">
              <input
                v-model="code"
                class="novo-input"
                maxlength="6"
                placeholder="6 位邮箱验证码"
                @confirm="onSubmit"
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

          <button
            type="button"
            class="novo-btn-primary"
            :disabled="submitting"
            @click="onSubmit"
          >
            {{ submitting ? '登录中…' : '登录' }}
          </button>
        </view>

        <view class="novo-meta-row">
          <view class="novo-check-wrap" @click="rememberEmail = !rememberEmail">
            <view :class="['novo-checkbox', { 'is-checked': rememberEmail }]">
              <view v-if="rememberEmail" class="novo-check-mark"><RecruitmentIcon name="check" /></view>
            </view>
            <text class="novo-muted-text">保持登录</text>
          </view>
          <text class="novo-text-link" @click="goForgot">忘记密码？</text>
        </view>

        <view style="margin-top: 20px">
          <button type="button" class="novo-btn-outline" @click="goRegister">
            创建新账号
          </button>
        </view>

        <view class="novo-divider">
          <view class="novo-divider-line" />
          <text class="novo-divider-text">或者</text>
          <view class="novo-divider-line" />
        </view>

        <button type="button" class="novo-btn-outline" @click="toggleMode">
          {{ mode === 'password' ? '使用邮箱验证码登录' : '使用账号密码登录' }}
        </button>

        <view v-if="demoMailbox && demoMailbox.email === email" class="mailbox-box">
          <text class="mailbox-head">内网演示收件箱</text>
          <text selectable class="mailbox-sub">
            {{ demoMailbox.inboxUrl }}（{{ demoMailbox.username }} / {{ demoMailbox.password }}）
          </text>
          <text class="mailbox-copy" @click="copyInboxUrl">复制收件箱地址</text>
        </view>
      </view>
    </view>

    <view class="novo-footer">
      <text>© 2026 UniLink.</text>
      <text>·</text>
      <text class="novo-footer-link" @click="openLicense('agreement')">用户协议</text>
      <text>·</text>
      <text class="novo-footer-link" @click="openLicense('privacy')">隐私政策</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { ref } from 'vue'
import { routeAfterAuth, sendCode, type DemoMailbox } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { useCodeCountdown } from '@/utils/countdown'

const LAST_EMAIL_KEY = 'unilink_last_email'

const mode = ref<'password' | 'code'>('password')
const savedEmail = uni.getStorageSync(LAST_EMAIL_KEY)
const email = ref<string>(typeof savedEmail === 'string' ? savedEmail : '')
const password = ref('')
const code = ref('')
const showPassword = ref(false)
const rememberEmail = ref(true)
const submitting = ref(false)
const sending = ref(false)

const storedDemo = uni.getStorageSync('unilink-demo-mailbox') as DemoMailbox | undefined
const demoMailbox = storedDemo && storedDemo.email ? storedDemo : null

const { countdown, start, syncFromError } = useCodeCountdown('login', () => email.value)

function toggleMode() {
  mode.value = mode.value === 'password' ? 'code' : 'password'
}

function copyInboxUrl() {
  if (!demoMailbox) return
  uni.setClipboardData({ data: demoMailbox.inboxUrl })
}

async function onSendCode() {
  const target = email.value.trim()
  if (!target) {
    uni.showToast({ title: '请先输入邮箱地址', icon: 'none' })
    return
  }
  sending.value = true
  try {
    const res = await sendCode(target, 'login')
    start(60)
    if (res.devCode) {
      uni.showToast({ title: `测试验证码：${res.devCode}`, icon: 'none', duration: 5000 })
    } else {
      uni.showToast({ title: '验证码已发送，请查收邮件', icon: 'none' })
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
    uni.showToast({ title: '请输入邮箱地址', icon: 'none' })
    return
  }
  const store = useUserStore()
  submitting.value = true
  try {
    if (mode.value === 'password') {
      if (!password.value) {
        uni.showToast({ title: '请输入登录密码', icon: 'none' })
        return
      }
      await store.loginPassword(target, password.value)
    } else {
      if (code.value.trim().length !== 6) {
        uni.showToast({ title: '请输入 6 位验证码', icon: 'none' })
        return
      }
      await store.login(target, code.value.trim())
    }
    if (rememberEmail.value) {
      uni.setStorageSync(LAST_EMAIL_KEY, target)
    } else {
      uni.removeStorageSync(LAST_EMAIL_KEY)
    }
    routeAfterAuth(store.me)
  } catch (err) {
    console.error(err)
  } finally {
    submitting.value = false
  }
}

function goForgot() {
  const query = email.value.trim() ? `?email=${encodeURIComponent(email.value.trim())}` : ''
  uni.navigateTo({ url: `/pages/auth/forgot${query}` })
}

function goRegister() {
  uni.navigateTo({ url: '/pages/auth/register' })
}

function openLicense(tab: string) {
  uni.navigateTo({ url: `/pages/license/index?tab=${tab}` })
}
</script>

<style scoped>
@import './novo-auth.css';

.mailbox-box {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: 16px;
  padding: 12px 14px;
  border-radius: 12px;
  border: 1px solid #d1d1cf;
  background: rgba(255, 255, 255, 0.65);
  font-size: 12px;
}

.mailbox-head {
  font-weight: 600;
  color: #1a1a18;
}

.mailbox-sub {
  color: #6b6b68;
  word-break: break-all;
}

.mailbox-copy {
  align-self: flex-start;
  margin-top: 2px;
  color: #1a1a18;
  text-decoration: underline;
  cursor: pointer;
}
</style>
