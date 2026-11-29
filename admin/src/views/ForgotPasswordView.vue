<template>
  <div class="novo-auth-shell">
    <header class="novo-auth-header">
      <router-link to="/login" class="novo-brand">
        <span class="novo-serif">Uni</span>
        <span class="novo-sans">Link</span>
        <span class="novo-console-tag">Admin</span>
      </router-link>
    </header>

    <main class="novo-auth-main">
      <section class="novo-auth-box">
        <h1 class="novo-heading">重置管理员密码</h1>
        <router-link to="/login" class="novo-back">← 返回登录</router-link>

        <form class="novo-form" @submit.prevent="onReset">
          <div class="novo-field">
            <label class="novo-label">管理员邮箱</label>
            <div class="novo-input-wrap">
              <input
                v-model="email"
                type="email"
                class="novo-input"
                placeholder="输入可接收邮件的管理员邮箱"
              >
            </div>
          </div>

          <div class="novo-field">
            <label class="novo-label">邮箱验证码</label>
            <div class="novo-code-row">
              <div class="novo-input-wrap" style="flex: 1">
                <input
                  v-model="code"
                  type="text"
                  maxlength="6"
                  class="novo-input"
                  placeholder="6 位数字验证码"
                >
              </div>
              <button
                type="button"
                class="novo-code-btn"
                :disabled="countdown > 0 || sending"
                @click="onSendCode"
              >
                {{ sending ? '发送中…' : countdown > 0 ? `${countdown}s 后重试` : '获取验证码' }}
              </button>
            </div>
          </div>

          <div class="novo-field">
            <label class="novo-label">设置新密码</label>
            <div class="novo-input-wrap">
              <input
                v-model="newPassword"
                :type="showPassword ? 'text' : 'password'"
                maxlength="64"
                class="novo-input novo-input--pwd"
                placeholder="至少 6 位字符"
              >
              <button
                type="button"
                class="novo-eye"
                aria-label="切换密码显示"
                @click="showPassword = !showPassword"
              >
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
              </button>
            </div>
          </div>

          <button type="submit" class="novo-primary-btn" :disabled="submitting || !canSubmit">
            {{ submitting ? '正在重置…' : '重置密码并登录' }}
          </button>
        </form>
      </section>
    </main>

    <footer class="novo-auth-footer">© 2026 UniLink Governance Console.</footer>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { sendLoginCode } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'
import { useCodeCountdown } from '@/utils/countdown'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const email = ref(typeof route.query.email === 'string' ? route.query.email : '')
const code = ref('')
const newPassword = ref('')
const showPassword = ref(false)
const sending = ref(false)
const submitting = ref(false)

const { countdown, start, syncFromError } = useCodeCountdown('login', () => email.value)

const canSubmit = computed(() =>
  Boolean(email.value.trim() && code.value.trim().length === 6 && newPassword.value.length >= 6),
)

async function onSendCode() {
  const target = email.value.trim()
  if (!target) {
    ElMessage.warning('请输入管理员邮箱')
    return
  }
  sending.value = true
  try {
    const result = await sendLoginCode(target)
    start(60)
    if (result.devCode) {
      ElMessage({ message: `测试验证码：${result.devCode}`, duration: 5000, showClose: true })
    } else {
      ElMessage.success('验证码已发送，请查收邮件')
    }
  } catch (err) {
    syncFromError(err)
  } finally {
    sending.value = false
  }
}

async function onReset() {
  const target = email.value.trim()
  if (!target || code.value.trim().length !== 6 || newPassword.value.length < 6) {
    ElMessage.warning('请完整填写邮箱、6 位验证码与新密码')
    return
  }
  submitting.value = true
  try {
    await authStore.resetPassword(target, code.value.trim(), newPassword.value)
    if (authStore.me?.role !== 'admin') {
      authStore.logout()
      ElMessage.error('该账号没有管理员权限')
      return
    }
    ElMessage.success('密码已重置')
    await router.push('/verifications')
  } catch (err) {
    console.error(err)
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.novo-auth-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background-color: #f0f0ee;
  background-image: radial-gradient(rgba(26, 26, 24, 0.13) 1px, transparent 1px);
  background-size: 20px 20px;
  color: #1a1a18;
}

.novo-auth-header {
  height: 72px;
  padding: 0 40px;
  display: flex;
  align-items: center;
}

.novo-brand {
  display: inline-flex;
  align-items: baseline;
  color: #1a1a18;
  text-decoration: none;
}

.novo-serif {
  font-family: Georgia, 'Times New Roman', 'Songti SC', serif;
  font-size: 23px;
  letter-spacing: -0.02em;
}

.novo-sans {
  font-size: 22px;
  font-weight: 800;
  letter-spacing: -0.03em;
}

.novo-console-tag {
  margin-left: 8px;
  padding: 2px 7px;
  border-radius: 6px;
  border: 1px solid #d1d1cf;
  font-size: 11px;
  font-weight: 500;
  color: #5c5c58;
}

.novo-auth-main {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px 24px;
}

.novo-auth-box {
  width: 100%;
  max-width: 360px;
}

.novo-heading {
  margin: 0 0 8px;
  font-size: 24px;
  font-weight: 500;
  letter-spacing: -0.025em;
  color: #1a1a18;
}

.novo-back {
  display: inline-flex;
  align-items: center;
  margin-bottom: 24px;
  font-size: 12.5px;
  color: #6b6b68;
  text-decoration: none;
}

.novo-back:hover {
  color: #1a1a18;
}

.novo-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.novo-field {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.novo-label {
  font-size: 13px;
  font-weight: 500;
  color: #1a1a18;
}

.novo-input-wrap {
  position: relative;
  display: flex;
  align-items: center;
  height: 44px;
  border-radius: 12px;
  border: 1px solid #d1d1cf;
  background: rgba(240, 240, 238, 0.88);
  transition: border-color 0.16s ease, box-shadow 0.16s ease, background-color 0.16s ease;
}

.novo-input-wrap:focus-within {
  border-color: rgba(26, 26, 24, 0.55);
  background: #f8f8f6;
  box-shadow: 0 0 0 3px rgba(26, 26, 24, 0.07);
}

.novo-input {
  width: 100%;
  height: 100%;
  padding: 0 14px;
  border: none;
  outline: none;
  background: transparent;
  font-size: 14px;
  color: #1a1a18;
}

.novo-input--pwd {
  padding-right: 42px;
}

.novo-eye {
  position: absolute;
  right: 4px;
  width: 36px;
  height: 36px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: #6b6b68;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.novo-eye:hover {
  color: #1a1a18;
  background: rgba(26, 26, 24, 0.06);
}

.novo-code-row {
  display: flex;
  gap: 8px;
}

.novo-code-btn {
  flex-shrink: 0;
  height: 44px;
  min-width: 118px;
  padding: 0 14px;
  border-radius: 12px;
  border: 1px solid #d1d1cf;
  background: rgba(240, 240, 238, 0.92);
  color: #1a1a18;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
}

.novo-code-btn:hover:not(:disabled) {
  background: #e6e6e3;
}

.novo-code-btn:disabled {
  background: #e4e4e1;
  color: #7c7c78;
  cursor: not-allowed;
}

.novo-primary-btn {
  height: 44px;
  width: 100%;
  border: none;
  border-radius: 12px;
  background: #1a1a18;
  color: #f0f0ee;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: opacity 0.15s ease;
}

.novo-primary-btn:hover:not(:disabled) {
  opacity: 0.9;
}

.novo-primary-btn:disabled {
  opacity: 0.48;
  cursor: not-allowed;
}

.novo-auth-footer {
  min-height: 68px;
  padding: 20px 24px;
  text-align: center;
  font-size: 12px;
  color: #6b6b68;
}
</style>
