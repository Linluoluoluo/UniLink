<template>
  <view class="page">
    <view class="form">
      <view class="photo-area" @click="onChoosePhoto">
        <image v-if="photo" class="photo" :src="photo" mode="aspectFit" />
        <view v-else class="photo-placeholder">
          <text class="photo-placeholder-text">点击选择学生证照片</text>
        </view>
      </view>
      <text class="hint">照片仅管理员审核可见；审核通过后绑定学校并完成认证</text>
      <button class="primary-btn" :disabled="!photo || loading" @click="onSubmit">提交审核</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { submitManualVerify } from '@/api/auth'
import { chooseImageAsBase64 } from '@/utils/image'

const photo = ref('')
const loading = ref(false)

async function onChoosePhoto() {
  try {
    photo.value = await chooseImageAsBase64()
  } catch (e) {
    console.error(e)
  }
}

async function onSubmit() {
  if (!photo.value) {
    return
  }
  loading.value = true
  try {
    await submitManualVerify(photo.value)
    uni.showToast({ title: '已提交，等待管理员审核', icon: 'none' })
    uni.reLaunch({ url: '/pages/auth/guide' })
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.form {
  width: 100%;
  margin-top: 60rpx;
}

.photo-area {
  display: flex;
  justify-content: center;
  align-items: center;
  width: 100%;
  height: 480rpx;
  background-color: var(--ul-surface, #ffffff);
  border-radius: 20rpx;
  overflow: hidden;
}

.photo {
  width: 100%;
  height: 100%;
}

.photo-placeholder {
  display: flex;
  justify-content: center;
  align-items: center;
  width: 100%;
  height: 100%;
}

.photo-placeholder-text {
  font-size: 26rpx;
  color: var(--ul-text-soft, #627168);
}

.hint {
  display: block;
  margin-top: 16rpx;
  font-size: 22rpx;
  color: #9b6d16;
}
</style>
