import { useUserStore } from '@/stores/user'
import { getToken } from '@/utils/request'

export async function ensureCampus(allowUninitialized = false) {
  if (!getToken()) {
    uni.reLaunch({ url: '/pages/auth/login' })
    return null
  }
  const user = await useUserStore().fetchMe()
  if (user.authStatus !== 'approved' || user.schoolId === null) {
    uni.reLaunch({ url: '/pages/auth/guide' })
    return null
  }
  if (!allowUninitialized && user.profileInitialized === false) {
    uni.reLaunch({ url: '/pages/auth/setup-profile' })
    return null
  }
  return user
}
