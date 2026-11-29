<template>
  <div class="login-wrap review-login">
    <el-card class="login-card">
      <div class="review-login-brand"><span>U</span><strong>UniLink</strong></div>
      <h1 class="login-title">登录管理后台</h1>
      <el-form label-position="top">
        <el-form-item label="邮箱">
          <el-input v-model="email" type="email" autocomplete="username" placeholder="管理员邮箱" />
        </el-form-item>
        <el-form-item label="验证码">
          <div class="code-row">
            <el-input v-model="code" autocomplete="one-time-code" placeholder="验证码" @keyup.enter="onLogin" />
            <el-button :disabled="countdown > 0 || sending" @click="onSendCode">
              {{ countdown > 0 ? `${countdown}s 后重发` : '发送验证码' }}
            </el-button>
          </div>
        </el-form-item>
        <el-button class="login-btn" type="primary" :loading="loading" @click="onLogin">
          登录
        </el-button>
      </el-form>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { sendLoginCode } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const authStore = useAuthStore()
const email = ref('')
const code = ref('')
const loading = ref(false)
const sending = ref(false)
const countdown = ref(0)
let timer: ReturnType<typeof setInterval> | null = null

async function onSendCode() {
  if (!email.value) {
    ElMessage.warning('请输入邮箱')
    return
  }
  sending.value = true
  try {
    const result = await sendLoginCode(email.value)
    if (result.devCode) {
      ElMessage({ message: `开发模式验证码：${result.devCode}`, duration: 5000, showClose: true })
    } else {
      ElMessage.success('验证码已发送')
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

async function onLogin() {
  if (!email.value || !code.value) {
    ElMessage.warning('请输入邮箱与验证码')
    return
  }
  loading.value = true
  try {
    await authStore.login(email.value, code.value)
    if (authStore.me?.role !== 'admin') {
      authStore.logout()
      ElMessage.error('该账号没有管理员权限')
      return
    }
    ElMessage.success('登录成功')
    await router.push('/verifications')
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-wrap {
  display: flex;
  justify-content: center;
  align-items: center;
  height: 100vh;
}

.login-card {
  width: 380px;
}

.login-title {
  margin: 0 0 24px;
  text-align: center;
  color: #409eff;
}

.code-row {
  display: flex;
  width: 100%;
}

.code-row .el-input {
  flex: 1;
  margin-right: 8px;
}

.login-btn {
  width: 100%;
}
</style>

<style src="./admin/refined-admin.css"></style>
