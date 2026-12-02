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
        <text class="novo-title novo-title--tight">校园邮箱认证</text>
        <view class="novo-back-link" @click="goBack">
          <RecruitmentIcon name="back" /><text>返回认证方式选择</text>
        </view>

        <view class="novo-stack novo-stack--lg">
          <view class="novo-field">
            <text class="novo-label">高校教育邮箱</text>
            <view class="novo-input-wrap">
              <input
                v-model="campusEmail"
                class="novo-input"
                placeholder="例如：student@hainanu.edu.cn"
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
          </view>

          <text class="novo-muted-text" style="line-height: 1.55">
            仅支持高校域名白名单内的教育邮箱（如 `@hainanu.edu.cn`）；若暂无教育邮箱，请返回选择学生证人工核验。
          </text>

          <button
            type="button"
            class="novo-btn-primary"
            :disabled="submitting || !campusEmail.trim() || code.trim().length !== 6"
            @click="onSubmit"
          >
            {{ submitting ? '核验中…' : '验证并下一步设置昵称' }}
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
import { ref } from 'vue'
import { routeAfterAuth, sendCode, verifyCampusEmail } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { useCodeCountdown } from '@/utils/countdown'

const campusEmail = ref('')
const code = ref('')
const submitting = ref(false)
const sending = ref(false)

const { countdown, start, syncFromError } = useCodeCountdown('verify', () => campusEmail.value)

async function onSendCode() {
  const target = campusEmail.value.trim()
  if (!target) {
    uni.showToast({ title: '请输入高校教育邮箱', icon: 'none' })
    return
  }
  sending.value = true
  try {
    const res = await sendCode(target, 'verify')
    start(60)
    if (res.devCode) {
      uni.showToast({ title: `测试验证码：${res.devCode}`, icon: 'none', duration: 5000 })
    } else {
      uni.showToast({ title: '验证码已发送至校园邮箱', icon: 'none' })
    }
  } catch (err) {
    syncFromError(err)
  } finally {
    sending.value = false
  }
}

async function onSubmit() {
  const target = campusEmail.value.trim()
  if (!target || code.value.trim().length !== 6) {
    uni.showToast({ title: '请输入校园邮箱与 6 位验证码', icon: 'none' })
    return
  }
  submitting.value = true
  try {
    await verifyCampusEmail(target, code.value.trim())
    const store = useUserStore()
    const me = await store.fetchMe()
    uni.showToast({ title: '高校认证通过', icon: 'none' })
    routeAfterAuth(me)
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
    uni.reLaunch({ url: '/pages/auth/guide' })
  }
}
</script>

<style scoped>
@import './novo-auth.css';
</style>
