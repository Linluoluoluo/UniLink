<template>
  <view class="novo-shell">
    <view class="novo-header">
      <view class="novo-wordmark" @click="goBack">
        <text class="novo-wordmark-serif">Uni</text>
        <text class="novo-wordmark-sans">Link</text>
      </view>
    </view>

    <view class="novo-main">
      <view class="novo-container">
        <text class="novo-title novo-title--tight">证件人工认证</text>
        <view class="novo-back-link" @click="goBack">
          <RecruitmentIcon name="back" /><text>返回认证方式选择</text>
        </view>

        <view class="novo-stack novo-stack--lg">
          <view class="novo-field">
            <text class="novo-label">证件真实姓名（严格保密，仅审核核对）</text>
            <view class="novo-input-wrap">
              <input
                v-model="realName"
                class="novo-input"
                maxlength="32"
                placeholder="需与上传证件上的姓名一致"
              >
            </view>
          </view>

          <view class="novo-field">
            <text class="novo-label">学生证 / 一卡通 / 毕业证照片</text>
            <view class="upload-box" @click="onChoosePhoto">
              <image v-if="photo" class="upload-preview" :src="photo" mode="aspectFit" />
              <view v-else class="upload-empty">
                <text class="upload-plus">＋</text>
                <text class="upload-title">点击选择或拍摄证件照</text>
                <text class="novo-muted-text">需清晰展示学校名称与姓名，仅后台审核员可见</text>
              </view>
            </view>
          </view>

          <button
            v-if="photo"
            type="button"
            class="novo-btn-outline"
            @click="onChoosePhoto"
          >
            重新选择照片
          </button>

          <button
            type="button"
            class="novo-btn-primary"
            :disabled="!photo || !realName.trim() || submitting"
            @click="onSubmit"
          >
            {{ submitting ? '正在上传…' : '提交人工审核' }}
          </button>
        </view>
      </view>
    </view>

    <view class="novo-footer">
      <text>审核通过后，进入社区时将引导设置头像与昵称</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { ref } from 'vue'
import { submitManualVerify } from '@/api/auth'
import { chooseImageAsBase64 } from '@/utils/image'

const realName = ref('')
const photo = ref('')
const submitting = ref(false)

async function onChoosePhoto() {
  try {
    photo.value = await chooseImageAsBase64()
  } catch (err) {
    console.error(err)
  }
}

async function onSubmit() {
  if (!realName.value.trim()) {
    uni.showToast({ title: '请填写证件上的真实姓名', icon: 'none' })
    return
  }
  if (!photo.value) {
    uni.showToast({ title: '请先上传证件照片', icon: 'none' })
    return
  }
  submitting.value = true
  try {
    await submitManualVerify(photo.value, realName.value.trim())
    uni.showToast({ title: '已提交，请等待管理员审核', icon: 'none' })
    uni.reLaunch({ url: '/pages/auth/guide' })
  } catch (err) {
    console.error(err)
  } finally {
    submitting.value = false
  }
}

function goBack() {
  if (getCurrentPages().length > 1) {
    uni.navigateBack()
  } else {
    uni.reLaunch({ url: '/pages/auth/guide' })
  }
}
</script>

<style scoped>
@import './novo-auth.css';

.upload-box {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 200px;
  border-radius: 12px;
  border: 1.5px dashed #c4c4c0;
  background: rgba(248, 248, 246, 0.85);
  overflow: hidden;
  cursor: pointer;
}

.upload-preview {
  width: 100%;
  height: 100%;
}

.upload-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 0 20px;
  text-align: center;
}

.upload-plus {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: #e4e4e1;
  color: #1a1a18;
  font-size: 20px;
}

.upload-title {
  font-size: 13.5px;
  font-weight: 500;
  color: #1a1a18;
}
</style>
