<template>
  <view class="page refined-page rf-plum rf-auth">
    <view class="rf-title-block">
      <view class="rf-brand"><text class="rf-brand-mark">U</text><text>UniLink</text></view>
      <text class="rf-title">创建账号</text>
    </view>
    <view class="form ul-panel rf-fields">
      <button v-if="demoMode && !mailbox" class="primary-btn" :disabled="sending" @click="onAllocate">
        领取内网测试邮箱并发送验证码
      </button>
      <view v-if="mailbox" class="rf-demo">
        <button class="rf-disclosure" :aria-expanded="mailboxOpen" @click="mailboxOpen = !mailboxOpen">测试收件箱 <text>{{ mailboxOpen ? '−' : '+' }}</text></button>
        <view v-if="mailboxOpen" class="mailbox-card">
          <text class="mailbox-title">你的独立测试收件箱</text>
          <text selectable>地址：{{ mailbox.inboxUrl }}</text>
          <text selectable>用户名：{{ mailbox.username }}</text>
          <text selectable>密码：{{ mailbox.password }}</text>
          <text class="hint">请保存凭据；换设备登录时仍需用它收取验证码。</text>
          <button class="sub-btn" @click="copyInboxUrl">复制收件箱地址</button>
        </view>
      </view>
      <view class="rf-field"><text class="rf-label">邮箱</text><input v-model="email" class="input" :disabled="demoMode" aria-label="邮箱" placeholder="邮箱"></view>
      <text class="rf-label">验证码</text>
      <view class="code-row">
        <input v-model="code" class="input code-input" aria-label="验证码" placeholder="验证码">
        <button class="sub-btn" :disabled="countdown > 0 || sending" @click="onSendCode">
          {{ countdown > 0 ? `${countdown}s` : '发送验证码' }}
        </button>
      </view>
      <view class="rf-field"><text class="rf-label">昵称</text><input v-model="nickname" class="input top-gap" aria-label="昵称" placeholder="昵称（前台展示）"></view>
      <view class="rf-field"><text class="rf-label">真实姓名</text><input v-model="realName" class="input top-gap" aria-label="真实姓名" placeholder="真实姓名"></view>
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
import { allocateDemoMailbox, sendCode, type DemoMailbox } from '@/api/auth'
import { useUserStore } from '@/stores/user'

const email = ref('')
const mailboxOpen = ref(false)
const demoMode = import.meta.env.VITE_DEMO_MAILPIT === 'true'
const savedMailbox = uni.getStorageSync('unilink-demo-mailbox') as DemoMailbox | null
const mailbox = ref<DemoMailbox | null>(demoMode && savedMailbox?.email ? savedMailbox : null)
if (mailbox.value) {
  email.value = mailbox.value.email
}
const code = ref('')
const nickname = ref('')
const realName = ref('')
const loading = ref(false)
const sending = ref(false)
const countdown = ref(0)
let timer: ReturnType<typeof setInterval> | null = null

async function onAllocate() {
  sending.value = true
  try {
    const result = await allocateDemoMailbox()
    if (!result.demoMailbox) {
      throw new Error('测试邮箱分配失败')
    }
    mailbox.value = result.demoMailbox
    email.value = result.demoMailbox.email
    uni.setStorageSync('unilink-demo-mailbox', result.demoMailbox)
    uni.showToast({ title: result.devCode ? `验证码：${result.devCode}` : '已发送验证码', icon: 'none', duration: 5000 })
    startCountdown()
  } catch (e) {
    console.error(e)
  } finally {
    sending.value = false
  }
}

function copyInboxUrl() {
  if (mailbox.value) {
    uni.setClipboardData({ data: mailbox.value.inboxUrl })
  }
}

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
.mailbox-card {
  display: flex;
  flex-direction: column;
  gap: 10rpx;
  margin-bottom: 24rpx;
  padding: 24rpx;
  border-radius: 16rpx;
  background: var(--ul-primary-soft, #dcefe4);
  overflow-wrap: anywhere;
}
.mailbox-title {
  font-weight: bold;
}

.top-gap {
  margin-top: 24rpx;
}

.hint {
  display: block;
  margin-top: 16rpx;
  font-size: 22rpx;
  color: #9b6d16;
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

<style scoped src="../../components/refined-mobile.css"></style>
