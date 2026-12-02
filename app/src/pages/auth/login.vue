<template>
  <view class="td-page auth-page">
    <view class="auth-head">
      <text class="auth-brand">UniLink</text>
      <t-link theme="primary" content="社区公约" @click="openLicense('convention')" />
    </view>

    <view class="auth-body">
      <text class="auth-title">登录</text>
      <text class="td-muted">同校同学的找同伴、组队与树洞社区</text>

      <view class="auth-form">
        <t-input v-model:value="email" label="邮箱" placeholder="请输入邮箱地址" clearable @enter="onSubmit" />
        <t-input v-if="mode === 'password'" v-model:value="password" label="密码" :type="showPassword ? 'text' : 'password'" :maxlength="64" placeholder="请输入密码" @enter="onSubmit">
          <template #suffix><t-icon :name="showPassword ? 'browse' : 'browse-off'" size="20px" @click="showPassword = !showPassword" /></template>
        </t-input>
        <t-input v-else v-model:value="code" label="验证码" type="number" :maxlength="6" placeholder="6 位邮箱验证码" @enter="onSubmit">
          <template #suffix>
            <t-button size="extra-small" variant="text" theme="primary" :disabled="countdown > 0 || sending" @click="onSendCode">{{ sending ? '发送中' : countdown > 0 ? `${countdown}s 后重试` : '获取验证码' }}</t-button>
          </template>
        </t-input>
      </view>

      <t-button theme="primary" size="large" block :loading="submitting" @click="onSubmit">登录</t-button>

      <view class="auth-meta">
        <t-checkbox v-model:checked="rememberEmail" label="保持登录" icon="rectangle" borderless />
        <t-link theme="primary" content="忘记密码？" @click="goForgot" />
      </view>

      <t-button variant="outline" size="large" block @click="goRegister">创建新账号</t-button>
      <t-divider content="或者" />
      <t-button variant="text" theme="primary" block @click="toggleMode">{{ mode === 'password' ? '使用邮箱验证码登录' : '使用账号密码登录' }}</t-button>

      <view v-if="demoMailbox && demoMailbox.email === email" class="mailbox-box">
        <text class="td-subtitle">内网演示收件箱</text>
        <text selectable class="td-muted">{{ demoMailbox.inboxUrl }}（{{ demoMailbox.username }} / {{ demoMailbox.password }}）</text>
        <t-link theme="primary" content="复制收件箱地址" @click="copyInboxUrl" />
      </view>
    </view>

    <view class="auth-footer">
      <text>© 2026 UniLink</text>
      <t-link size="small" content="用户协议" @click="openLicense('agreement')" />
      <t-link size="small" content="隐私政策" @click="openLicense('privacy')" />
    </view>
  </view>
</template>

<script setup lang="ts">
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
.auth-meta :deep(.t-checkbox) { padding-left: 0; background: transparent; }
.mailbox-box { display: flex; flex-direction: column; gap: 4px; padding: 12px; border-radius: var(--td-radius-default); background: var(--td-bg-color-secondarycontainer); word-break: break-all; }
</style>
