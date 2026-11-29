<template>
  <view class="novo-shell">
    <view class="novo-header">
      <view class="novo-wordmark">
        <text class="novo-wordmark-serif">Uni</text>
        <text class="novo-wordmark-sans">Link</text>
      </view>
    </view>

    <view class="novo-main">
      <view class="novo-container">
        <view class="novo-badge">步骤 3/3 · 已认证 {{ schoolLabel }}</view>
        <text class="novo-title novo-title--tight">设置头像与昵称</text>
        <text class="novo-subtitle">
          校园身份核验已完成，设置你的社区头像与展示昵称即可开始探索本校广场。
        </text>

        <view class="avatar-picker" @click="onChooseAvatar">
          <image v-if="avatar" :src="avatar" class="avatar-img" mode="aspectFill" />
          <view v-else class="avatar-placeholder">
            <text class="avatar-letter">{{ initialLetter }}</text>
          </view>
          <view class="avatar-texts">
            <text class="avatar-action">{{ avatar ? '点击更换头像' : '上传个人头像（选填）' }}</text>
            <text class="novo-muted-text">支持相册选择或拍照，自动裁剪压缩</text>
          </view>
        </view>

        <view class="novo-stack novo-stack--lg">
          <view class="novo-field">
            <text class="novo-label">社区昵称 *</text>
            <view class="novo-input-wrap">
              <input
                v-model="nickname"
                class="novo-input"
                maxlength="32"
                placeholder="例如：海风里的吉他手"
                @confirm="onSubmit"
              >
            </view>
          </view>

          <view class="novo-field">
            <text class="novo-label">年级（选填，点击快捷选择）</text>
            <view class="chip-wrap">
              <view
                v-for="item in gradeOptions"
                :key="item"
                :class="['chip-item', { 'is-selected': grade === item }]"
                @click="grade = grade === item ? '' : item"
              >
                <text>{{ item }}</text>
              </view>
            </view>
          </view>

          <view class="novo-field">
            <text class="novo-label">学院 / 书院（选填）</text>
            <view class="novo-input-wrap">
              <input
                v-model="college"
                class="novo-input"
                maxlength="64"
                placeholder="例如：计算机科学与技术学院"
              >
            </view>
          </view>

          <button
            type="button"
            class="novo-btn-primary"
            :disabled="saving || !nickname.trim()"
            @click="onSubmit"
          >
            {{ saving ? '正在保存…' : '完成并进入社区' }}
          </button>
        </view>
      </view>
    </view>

    <view class="novo-footer">
      <text>后续随时可在「我的 → 编辑资料」修改院系、专业与头像</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { useUserStore } from '@/stores/user'
import { chooseAvatarAsBase64 } from '@/utils/image'
import { ensureCampus } from '../buddy/guard'

const store = useUserStore()
const avatar = ref('')
const nickname = ref('')
const grade = ref('')
const college = ref('')
const saving = ref(false)

const gradeOptions = ['2022级本科', '2023级本科', '2024级本科', '2025级本科', '硕士研究生', '博士研究生']

const schoolLabel = computed(() => store.me?.schoolName || '本校')
const initialLetter = computed(() => {
  const trimmed = nickname.value.trim()
  return trimmed ? Array.from(trimmed)[0] : 'U'
})

async function onChooseAvatar() {
  try {
    avatar.value = await chooseAvatarAsBase64()
  } catch (err) {
    console.error(err)
  }
}

async function onSubmit() {
  const trimmed = nickname.value.trim()
  if (!trimmed) {
    uni.showToast({ title: '请先输入你的社区昵称', icon: 'none' })
    return
  }
  saving.value = true
  try {
    await store.saveProfile({
      nickname: trimmed,
      avatar: avatar.value || null,
      grade: grade.value.trim() || null,
      college: college.value.trim() || null,
      academy: store.me?.academy ?? null,
      major: store.me?.major ?? null,
    })
    uni.showToast({ title: '欢迎加入 UniLink', icon: 'none' })
    uni.reLaunch({ url: '/pages/index/index' })
  } catch (err) {
    console.error(err)
  } finally {
    saving.value = false
  }
}

onShow(async () => {
  const user = await ensureCampus(true)
  if (!user) return
  avatar.value = user.avatar ?? ''
  if (user.nickname && !user.nickname.startsWith('新同学_')) {
    nickname.value = user.nickname
  }
  grade.value = user.grade ?? ''
  college.value = user.college ?? ''
})
</script>

<style scoped>
@import './novo-auth.css';

.avatar-picker {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px;
  margin-bottom: 18px;
  border-radius: 12px;
  border: 1px solid #d1d1cf;
  background: rgba(248, 248, 246, 0.9);
  cursor: pointer;
}

.avatar-img {
  width: 56px;
  height: 56px;
  border-radius: 14px;
  flex-shrink: 0;
}

.avatar-placeholder {
  width: 56px;
  height: 56px;
  border-radius: 14px;
  background: #1a1a18;
  color: #f0f0ee;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.avatar-letter {
  font-size: 22px;
  font-weight: 600;
}

.avatar-texts {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.avatar-action {
  font-size: 13.5px;
  font-weight: 600;
  color: #1a1a18;
}

.chip-wrap {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.chip-item {
  height: 30px;
  padding: 0 10px;
  border-radius: 8px;
  border: 1px solid #d1d1cf;
  background: rgba(248, 248, 246, 0.85);
  color: #4a4a47;
  font-size: 12px;
  display: inline-flex;
  align-items: center;
  cursor: pointer;
}

.chip-item.is-selected {
  background: #1a1a18;
  border-color: #1a1a18;
  color: #f0f0ee;
}
</style>
