import { useChatStore } from '@/stores/chat'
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
  // 已认证用户进入任一页面时建立全局私聊连接（重复调用安全），用于未读红点与新消息横幅。
  useChatStore().connect(String(user.id))
  return user
}
