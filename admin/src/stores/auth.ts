import { defineStore } from 'pinia'
import { ref } from 'vue'
import {
  fetchMe as fetchMeApi,
  loginByEmailCode,
  loginByPassword,
  resetPasswordByCode,
  type AdminUser,
} from '@/api/auth'
import { clearToken, getToken, setToken } from '@/utils/request'

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string>(getToken())
  const me = ref<AdminUser | null>(null)

  async function login(email: string, code: string) {
    const result = await loginByEmailCode(email, code)
    token.value = result.token
    setToken(result.token)
    me.value = result.user
  }

  async function loginPassword(email: string, password: string) {
    const result = await loginByPassword(email, password)
    token.value = result.token
    setToken(result.token)
    me.value = result.user
  }

  async function resetPassword(email: string, code: string, newPassword: string) {
    const result = await resetPasswordByCode(email, code, newPassword)
    token.value = result.token
    setToken(result.token)
    me.value = result.user
  }

  async function fetchMe() {
    me.value = await fetchMeApi()
    return me.value
  }

  function logout() {
    token.value = ''
    me.value = null
    clearToken()
  }

  return { token, me, login, loginPassword, resetPassword, fetchMe, logout }
})
