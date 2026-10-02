<template>
  <view class="page">
    <view v-if="me" class="profile">
      <text class="nickname">{{ me.nickname }}</text>
      <view class="meta-row">
        <text class="meta">{{ me.schoolName || '未绑定学校' }}</text>
        <text class="meta">{{ me.identity === 'student' ? '在校生' : '校友' }}</text>
        <text class="badge" :class="me.authStatus === 'approved' ? 'badge-ok' : 'badge-pending'">
          {{ me.authStatus === 'approved' ? '已认证' : '待认证' }}
        </text>
      </view>
    </view>
    <view class="section">
      <text class="section-title">修改昵称</text>
      <view class="nickname-row">
        <input v-model="nicknameInput" class="input nickname-input" placeholder="新昵称">
        <button class="sub-btn" :disabled="saving" @click="onSaveNickname">保存</button>
      </view>
    </view>
    <button class="logout-btn" @click="onLogout">退出登录</button>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useUserStore } from '@/stores/user'
import { getToken } from '@/utils/request'

const store = useUserStore()
const me = ref(store.me)
const nicknameInput = ref('')
const saving = ref(false)

async function ensureAuthed() {
  if (!getToken()) {
    uni.reLaunch({ url: '/pages/auth/login' })
    return
  }
  try {
    const user = await store.fetchMe()
    if (user.authStatus !== 'approved') {
      uni.reLaunch({ url: '/pages/auth/guide' })
      return
    }
    me.value = user
    nicknameInput.value = user.nickname
  } catch (e) {
    console.error(e)
  }
}

async function onSaveNickname() {
  if (!nicknameInput.value.trim()) {
    uni.showToast({ title: '昵称不能为空', icon: 'none' })
    return
  }
  saving.value = true
  try {
    await store.updateMeNickname(nicknameInput.value.trim())
    me.value = store.me
    uni.showToast({ title: '已保存', icon: 'none' })
  } catch (e) {
    console.error(e)
  } finally {
    saving.value = false
  }
}

function onLogout() {
  store.logout()
  uni.reLaunch({ url: '/pages/auth/login' })
}

ensureAuthed()
</script>

<style scoped>
.profile {
  display: flex;
  flex-direction: column;
  align-items: center;
  margin-top: 40rpx;
  width: 100%;
}

.nickname {
  font-size: 48rpx;
  font-weight: bold;
  color: #333333;
}

.meta-row {
  display: flex;
  align-items: center;
  margin-top: 20rpx;
}

.meta {
  font-size: 26rpx;
  color: #8a8f99;
  margin-right: 20rpx;
}

.badge {
  font-size: 22rpx;
  border-radius: 999rpx;
  padding: 4rpx 20rpx;
}

.badge-ok {
  background-color: #e2f7e8;
  color: #2f9e4f;
}

.badge-pending {
  background-color: #fdf3dd;
  color: #c08b1c;
}

.section {
  width: 100%;
  margin-top: 60rpx;
  background-color: #ffffff;
  border-radius: 20rpx;
  padding: 36rpx;
  box-sizing: border-box;
}

.section-title {
  font-size: 30rpx;
  font-weight: bold;
  color: #333333;
}

.nickname-row {
  display: flex;
  align-items: center;
  margin-top: 24rpx;
}

.nickname-input {
  flex: 1;
}

.nickname-row .sub-btn {
  margin-left: 20rpx;
}

.logout-btn {
  width: 100%;
  height: 88rpx;
  line-height: 88rpx;
  margin-top: 80rpx;
  background-color: #ffffff;
  color: #d05a5a;
  font-size: 30rpx;
  border-radius: 16rpx;
}
</style>
