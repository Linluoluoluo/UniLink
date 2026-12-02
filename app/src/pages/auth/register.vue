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
        <text class="novo-title novo-title--tight">创建新账号</text>
        <view class="novo-back-link" @click="goBack">
          <RecruitmentIcon name="back" /><text>返回登录</text>
        </view>

        <button
          v-if="demoMode && !demoMailbox"
          type="button"
          class="novo-btn-outline"
          style="margin-bottom: 16px"
          :disabled="sending"
          @click="onAllocateDemo"
        >
          领取内网测试邮箱并获取验证码
        </button>

        <view v-if="demoMailbox" class="mailbox-box">
          <text class="mailbox-head">独立测试收件箱</text>
          <text selectable class="mailbox-sub">
            {{ demoMailbox.inboxUrl }}（{{ demoMailbox.username }} / {{ demoMailbox.password }}）
          </text>
          <text class="mailbox-copy" @click="copyInboxUrl">复制收件箱地址</text>
        </view>

        <view class="novo-stack novo-stack--lg">
          <view class="novo-field">
            <text class="novo-label">邮箱</text>
            <view class="novo-input-wrap">
              <input
                v-model="email"
                class="novo-input"
                :disabled="demoMode"
                placeholder="常用邮箱或校园邮箱"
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
            <text class="novo-label">密码</text>
            <view class="novo-input-wrap">
              <input
                v-model="password"
                class="novo-input novo-input--with-icon"
                :password="!showPassword"
                maxlength="64"
                placeholder="设置登录密码（至少 6 位）"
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

          <view class="agree-row" @click="agreed = !agreed">
            <view :class="['novo-checkbox', { 'is-checked': agreed }]">
              <view v-if="agreed" class="novo-check-mark"><RecruitmentIcon name="check" /></view>
            </view>
            <view class="agree-text">
              <text class="novo-muted-text">我已阅读并同意</text>
              <text class="agree-link" @click.stop="openLicense('agreement')">《用户协议》</text>
              <text class="agree-link" @click.stop="openLicense('privacy')">《隐私政策》</text>
              <text class="novo-muted-text">与</text>
              <text class="agree-link" @click.stop="openLicense('convention')">《社区公约》</text>
            </view>
          </view>

          <button
            type="button"
            class="novo-btn-primary"
            :disabled="submitting || !canSubmit"
            @click="onSubmit"
          >
            {{ submitting ? '创建中…' : '继续' }}
          </button>
        </view>
      </view>
    </view>

    <view class="novo-footer">
      <text>注册后完成校园认证，再设置头像与社区昵称</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { computed, ref } from 'vue'
import { allocateDemoMailbox, sendCode, type DemoMailbox } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { useCodeCountdown } from '@/utils/countdown'

const email = ref('')
const demoMode = import.meta.env.VITE_DEMO_MAILPIT === 'true'
const cachedDemo = uni.getStorageSync('unilink-demo-mailbox') as DemoMailbox | undefined
const demoMailbox = ref<DemoMailbox | null>(demoMode && cachedDemo?.email ? cachedDemo : null)
if (demoMailbox.value) {
  email.value = demoMailbox.value.email
}

const code = ref('')
const password = ref('')
const showPassword = ref(false)
const agreed = ref(true)
const submitting = ref(false)
const sending = ref(false)

const { countdown, start, syncFromError } = useCodeCountdown('register', () => email.value)

const canSubmit = computed(() =>
  Boolean(
    email.value.trim() &&
      code.value.trim().length === 6 &&
      password.value.length >= 6 &&
      agreed.value,
  ),
)

async function onAllocateDemo() {
  sending.value = true
  try {
    const res = await allocateDemoMailbox()
    if (!res.demoMailbox) throw new Error('测试邮箱分配失败')
    demoMailbox.value = res.demoMailbox
    email.value = res.demoMailbox.email
    uni.setStorageSync('unilink-demo-mailbox', res.demoMailbox)
    start(60)
    uni.showToast({
      title: res.devCode ? `验证码：${res.devCode}` : '验证码已发送',
      icon: 'none',
      duration: 5000,
    })
  } catch (err) {
    syncFromError(err)
  } finally {
    sending.value = false
  }
}

function copyInboxUrl() {
  if (!demoMailbox.value) return
  uni.setClipboardData({ data: demoMailbox.value.inboxUrl })
}

async function onSendCode() {
  const target = email.value.trim()
  if (!target) {
    uni.showToast({ title: '请输入邮箱地址', icon: 'none' })
    return
  }
  sending.value = true
  try {
    const res = await sendCode(target, 'register')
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
  if (code.value.trim().length !== 6) {
    uni.showToast({ title: '请输入 6 位验证码', icon: 'none' })
    return
  }
  if (password.value.length < 6) {
    uni.showToast({ title: '密码至少需要 6 位', icon: 'none' })
    return
  }
  if (!agreed.value) {
    uni.showToast({ title: '请先阅读并勾选用户协议与隐私政策', icon: 'none' })
    return
  }
  submitting.value = true
  try {
    const store = useUserStore()
    await store.register(target, code.value.trim(), password.value)
    uni.setStorageSync('unilink_last_email', target)
    uni.showToast({ title: '账号已创建，请完成校园认证', icon: 'none' })
    uni.reLaunch({ url: '/pages/auth/guide' })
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

function openLicense(tab: string) {
  uni.navigateTo({ url: `/pages/license/index?tab=${tab}` })
}
</script>

<style scoped>
@import './novo-auth.css';

.agree-row {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  cursor: pointer;
  padding-top: 2px;
}

.agree-row .novo-checkbox {
  margin-top: 2px;
}

.agree-text {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 1px;
  font-size: 12px;
  line-height: 1.55;
}

.agree-link {
  color: #1a1a18;
  font-weight: 500;
  text-decoration: underline;
  text-underline-offset: 2px;
}

.mailbox-box {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 16px;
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
}
</style>
