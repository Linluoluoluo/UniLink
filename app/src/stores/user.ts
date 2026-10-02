import { defineStore } from 'pinia'
import { ref } from 'vue'
import {
  fetchMe as fetchMeApi,
  loginByEmailCode,
  registerByEmailCode,
  type AuthUser,
} from '@/api/auth'
import { updateNickname } from '@/api/user'
import { clearToken, getToken, setToken } from '@/utils/request'

export const useUserStore = defineStore('user', () => {
  const me = ref<AuthUser | null>(null)
  const token = ref<string>(getToken())

  async function login(email: string, code: string) {
    const result = await loginByEmailCode(email, code)
    token.value = result.token
    setToken(result.token)
    me.value = result.user
  }

  async function register(email: string, code: string, nickname: string, realName: string) {
    const result = await registerByEmailCode(email, code, nickname, realName)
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

  function logout() {
    token.value = ''
    me.value = null
    clearToken()
  }

  return { me, token, login, register, fetchMe, updateMeNickname, logout }
})
