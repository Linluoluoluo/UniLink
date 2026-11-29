<template>
  <div class="novo-auth-shell">
    <header class="novo-auth-header">
      <div class="novo-brand">
        <span class="novo-serif">Uni</span>
        <span class="novo-sans">Link</span>
        <span class="novo-console-tag">Admin</span>
      </div>
    </header>

    <main class="novo-auth-main">
      <section class="novo-auth-box">
        <h1 class="novo-heading">治理工作台登录</h1>

        <form class="novo-form" @submit.prevent="onLogin">
          <div class="novo-input-wrap">
            <input
              v-model="email"
              type="email"
              autocomplete="username"
              class="novo-input"
              placeholder="管理员邮箱（如 admin@unilink.local）"
            >
          </div>

          <div v-if="mode === 'password'" class="novo-input-wrap">
            <input
              v-model="password"
              :type="showPassword ? 'text' : 'password'"
              autocomplete="current-password"
              maxlength="64"
              class="novo-input novo-input--pwd"
              placeholder="管理员密码"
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

          <div v-else class="novo-code-row">
            <div class="novo-input-wrap" style="flex: 1">
              <input
                v-model="code"
                type="text"
                maxlength="6"
                class="novo-input"
                placeholder="6 位邮箱验证码"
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

          <button type="submit" class="novo-primary-btn" :disabled="loading">
            {{ loading ? '登录中…' : '登录' }}
          </button>
        </form>

        <div class="novo-meta-row">
          <label class="novo-remember" @click.prevent="rememberEmail = !rememberEmail">
            <span :class="['novo-check', { checked: rememberEmail }]">
              <span v-if="rememberEmail">✓</span>
            </span>
            <span>记住邮箱</span>
          </label>
          <router-link
            :to="email.trim() ? `/forgot-password?email=${encodeURIComponent(email.trim())}` : '/forgot-password'"
            class="novo-forgot-link"
          >
            忘记密码？
          </router-link>
        </div>

        <div class="novo-divider">
          <span class="novo-line" />
          <span>或者</span>
          <span class="novo-line" />
        </div>

        <button
          type="button"
          class="novo-outline-btn"
          @click="mode = mode === 'password' ? 'code' : 'password'"
        >
          {{ mode === 'password' ? '使用邮箱验证码登录' : '使用账号密码登录' }}
        </button>
      </section>
    </main>

    <footer class="novo-auth-footer">© 2026 UniLink Governance Console.</footer>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { sendLoginCode } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'
import { useCodeCountdown } from '@/utils/countdown'

const SAVED_EMAIL_KEY = 'unilink_admin_saved_email'

const router = useRouter()
const authStore = useAuthStore()

const mode = ref<'password' | 'code'>('password')
const email = ref(window.localStorage.getItem(SAVED_EMAIL_KEY) ?? '')
const password = ref('')
const code = ref('')
const showPassword = ref(false)
const rememberEmail = ref(true)
const loading = ref(false)
const sending = ref(false)

const { countdown, start, syncFromError } = useCodeCountdown('login', () => email.value)

async function onSendCode() {
  const target = email.value.trim()
  if (!target) {
    ElMessage.warning('请先输入管理员邮箱')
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

async function onLogin() {
  const target = email.value.trim()
  if (!target) {
    ElMessage.warning('请输入管理员邮箱')
    return
  }
  loading.value = true
  try {
    if (mode.value === 'password') {
      if (!password.value) {
        ElMessage.warning('请输入管理员密码')
        return
      }
      await authStore.loginPassword(target, password.value)
    } else {
      if (code.value.trim().length !== 6) {
        ElMessage.warning('请输入 6 位验证码')
        return
      }
      await authStore.login(target, code.value.trim())
    }
    if (authStore.me?.role !== 'admin') {
      authStore.logout()
      ElMessage.error('该账号没有管理员权限')
      return
    }
    if (rememberEmail.value) {
      window.localStorage.setItem(SAVED_EMAIL_KEY, target)
    } else {
      window.localStorage.removeItem(SAVED_EMAIL_KEY)
    }
    ElMessage.success('登录成功')
    await router.push('/verifications')
  } catch (err) {
    console.error(err)
  } finally {
    loading.value = false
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
  user-select: none;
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
  margin: 0 0 26px;
  font-size: 24px;
  font-weight: 500;
  letter-spacing: -0.025em;
  color: #1a1a18;
}

.novo-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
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

.novo-meta-row {
  margin-top: 12px;
  min-height: 28px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
}

.novo-remember {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: #6b6b68;
  cursor: pointer;
  user-select: none;
}

.novo-check {
  width: 14px;
  height: 14px;
  border-radius: 4px;
  border: 1px solid #1a1a18;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 10px;
  font-weight: 700;
}

.novo-check.checked {
  background: #1a1a18;
  color: #f0f0ee;
}

.novo-forgot-link {
  color: #6b6b68;
  text-decoration: none;
}

.novo-forgot-link:hover {
  color: #1a1a18;
  text-decoration: underline;
  text-underline-offset: 3px;
}

.novo-divider {
  margin: 22px 0;
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 12px;
  color: #6b6b68;
}

.novo-line {
  flex: 1;
  height: 1px;
  background: #d8d8d5;
}

.novo-outline-btn {
  height: 44px;
  width: 100%;
  border-radius: 12px;
  border: 1px solid #d1d1cf;
  background: rgba(240, 240, 238, 0.85);
  color: #1a1a18;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.novo-outline-btn:hover {
  background: #e4e4e1;
}

.novo-auth-footer {
  min-height: 68px;
  padding: 20px 24px;
  text-align: center;
  font-size: 12px;
  color: #6b6b68;
}
</style>
