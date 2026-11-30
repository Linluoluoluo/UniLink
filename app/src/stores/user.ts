import { defineStore } from 'pinia'
import { ref } from 'vue'
import {
  fetchMe as fetchMeApi,
  loginByEmailCode,
  loginByPassword,
  registerByEmailCode,
  resetPasswordByCode,
  type AuthUser,
} from '@/api/auth'
import {
  updateNickname,
  updatePassword,
  updateProfile,
  type UpdateProfilePayload,
} from '@/api/user'
import { clearToken, getToken, setToken } from '@/utils/request'
import { useChatStore } from './chat'

export const useUserStore = defineStore('user', () => {
  const me = ref<AuthUser | null>(null)
  const token = ref<string>(getToken())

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

  async function register(
    email: string,
    code: string,
    password?: string,
    nickname?: string,
    realName?: string,
  ) {
    const result = await registerByEmailCode(email, code, password, nickname, realName)
    token.value = result.token
    setToken(result.token)
    me.value = result.user
  }

  async function fetchMe() {
    me.value = await fetchMeApi()
    return me.value
  }

  async function updateMeNickname(nickname: string) {
    me.value = await updateNickname(nickname)
    return me.value
  }

  async function saveProfile(payload: UpdateProfilePayload) {
    me.value = await updateProfile(payload)
    return me.value
  }

  async function savePassword(oldPassword: string, newPassword: string) {
    me.value = await updatePassword(oldPassword, newPassword)
    return me.value
  }

  function logout() {
    useChatStore().disconnect()
    token.value = ''
    me.value = null
    clearToken()
  }

  return {
    me,
    token,
    login,
    loginPassword,
    resetPassword,
    register,
    fetchMe,
    updateMeNickname,
    saveProfile,
    savePassword,
    logout,
  }
})
