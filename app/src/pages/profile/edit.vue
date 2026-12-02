<template>
  <view class="page refined-page ul-page edit-profile-page">
    <view class="ul-page-header">
      <view>
        <text class="ul-title">完善资料与密码</text>
        <text class="ul-subtitle">头像与院系信息会展示在你的名片上，同校同学点你的头像就能看到。</text>
      </view>
    </view>

    <view class="ul-panel section-card">
      <view class="avatar-row" @click="onChooseAvatar">
        <image v-if="avatar" :src="avatar" class="avatar-preview" mode="aspectFill" />
        <text v-else class="avatar-fallback">{{ nameInitial(nickname || '同') }}</text>
        <view class="avatar-meta">
          <text class="avatar-cta">点击更换个人头像</text>
          <text class="ul-muted">支持相册或拍照，自动裁剪压缩</text>
        </view>
        <text class="arrow">›</text>
      </view>

      <view class="ul-field">
        <text class="ul-label">社区昵称 *</text>
        <input v-model="nickname" class="ul-input" maxlength="32" placeholder="输入前台展示昵称">
      </view>

      <view class="ul-field">
        <text class="ul-label">年级 / 培养层次</text>
        <input v-model="grade" class="ul-input" maxlength="32" placeholder="例如：2023级本科">
        <view class="quick-chips">
          <button
            v-for="item in gradeOptions"
            :key="item"
            type="button"
            :class="['ul-chip', { 'is-active': grade === item }]"
            @click="grade = item"
          >
            {{ item }}
          </button>
        </view>
      </view>

      <view class="ul-field">
        <text class="ul-label">所属学院</text>
        <input v-model="college" class="ul-input" maxlength="64" placeholder="例如：计算机科学与技术学院">
        <view class="quick-chips">
          <button
            v-for="item in collegeOptions"
            :key="item"
            type="button"
            :class="['ul-chip', { 'is-active': college === item }]"
            @click="college = item"
          >
            {{ item }}
          </button>
        </view>
      </view>

      <view class="ul-field">
        <text class="ul-label">所属书院（选填）</text>
        <input v-model="academy" class="ul-input" maxlength="64" placeholder="例如：乘风书院 / 子衿书院">
        <view class="quick-chips">
          <button
            v-for="item in academyOptions"
            :key="item"
            type="button"
            :class="['ul-chip', { 'is-active': academy === item }]"
            @click="academy = item"
          >
            {{ item }}
          </button>
        </view>
      </view>

      <view class="ul-field">
        <text class="ul-label">专业名称</text>
        <input v-model="major" class="ul-input" maxlength="64" placeholder="例如：软件工程 / 人工智能">
      </view>

      <button type="button" class="ul-primary" :disabled="savingProfile" @click="onSaveProfile">
        {{ savingProfile ? '正在保存…' : '保存个人资料' }}
      </button>
    </view>

    <view class="ul-panel section-card">
      <view class="ul-row">
        <text class="ul-section-title">{{ hasPassword ? '修改登录密码' : '设置登录密码' }}</text>
        <text :class="['ul-tag', hasPassword ? 'ul-tag--green' : 'ul-tag--amber']">
          {{ hasPassword ? '已开启密码登录' : '未设置密码' }}
        </text>
      </view>
      <text class="ul-help">设置密码后，在登录页既可用邮箱验证码登录，也可直接输入密码登录。</text>

      <view v-if="hasPassword" class="ul-field">
        <text class="ul-label">当前原密码</text>
        <input v-model="oldPassword" class="ul-input" password maxlength="64" placeholder="输入当前密码">
      </view>

      <view class="ul-field">
        <text class="ul-label">新登录密码（6-64 位）</text>
        <input v-model="newPassword" class="ul-input" password maxlength="64" placeholder="输入新密码">
      </view>

      <view class="ul-field">
        <text class="ul-label">确认新密码</text>
        <input v-model="confirmPassword" class="ul-input" password maxlength="64" placeholder="再次输入新密码">
      </view>

      <button type="button" class="ul-secondary pwd-btn" :disabled="savingPassword" @click="onSavePassword">
        {{ savingPassword ? '正在更新…' : hasPassword ? '更新登录密码' : '保存并启用密码登录' }}
      </button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { nameInitial } from '@/api/buddy'
import { useUserStore } from '@/stores/user'
import { chooseAvatarAsBase64 } from '@/utils/image'
import { ensureCampus } from '../buddy/guard'

const store = useUserStore()
const avatar = ref('')
const nickname = ref('')
const grade = ref('')
const college = ref('')
const academy = ref('')
const major = ref('')
const oldPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const savingProfile = ref(false)
const savingPassword = ref(false)

const hasPassword = computed(() => Boolean(store.me?.hasPassword))

const gradeOptions = ['2022级本科', '2023级本科', '2024级本科', '2025级本科', '硕士研究生', '博士研究生']
const collegeOptions = [
  '计算机科学与技术学院',
  '信息与通信工程学院',
  '网络空间安全学院',
  '国际商学院',
  '法学院',
  '热带农林学院',
]
const academyOptions = ['乘风书院', '子衿书院', '凤翔书院', '丹心书院', '天工书院', '檀雅书院']

async function onChooseAvatar() {
  try {
    avatar.value = await chooseAvatarAsBase64()
  } catch (err) {
    console.error(err)
  }
}

async function onSaveProfile() {
  const trimmed = nickname.value.trim()
  if (!trimmed) {
    uni.showToast({ title: '昵称不能为空', icon: 'none' })
    return
  }
  savingProfile.value = true
  try {
    await store.saveProfile({
      nickname: trimmed,
      avatar: avatar.value || null,
      college: college.value.trim() || null,
      academy: academy.value.trim() || null,
      major: major.value.trim() || null,
      grade: grade.value.trim() || null,
    })
    uni.showToast({ title: '个人资料已保存', icon: 'none' })
  } catch (err) {
    console.error(err)
  } finally {
    savingProfile.value = false
  }
}

async function onSavePassword() {
  if (newPassword.value.length < 6) {
    uni.showToast({ title: '新密码至少 6 位', icon: 'none' })
    return
  }
  if (newPassword.value !== confirmPassword.value) {
    uni.showToast({ title: '两次输入的新密码不一致', icon: 'none' })
    return
  }
  if (hasPassword.value && !oldPassword.value) {
    uni.showToast({ title: '请输入原密码', icon: 'none' })
    return
  }
  savingPassword.value = true
  try {
    await store.savePassword(oldPassword.value, newPassword.value)
    oldPassword.value = ''
    newPassword.value = ''
    confirmPassword.value = ''
    uni.showToast({ title: '登录密码已更新', icon: 'none' })
  } catch (err) {
    console.error(err)
  } finally {
    savingPassword.value = false
  }
}

onShow(async () => {
  const user = await ensureCampus(true)
  if (!user) return
  avatar.value = user.avatar ?? ''
  nickname.value = user.nickname
  grade.value = user.grade ?? ''
  college.value = user.college ?? ''
  academy.value = user.academy ?? ''
  major.value = user.major ?? ''
})
</script>

<style scoped>
@import '../buddy/buddy-ui.css';

.edit-profile-page {
  padding-bottom: 36px;
}

.section-card {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.avatar-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 6px 0 14px;
  border-bottom: 1px solid #eef1ef;
  cursor: pointer;
}

.avatar-preview {
  width: 56px;
  height: 56px;
  flex-shrink: 0;
  border-radius: 14px;
  border: 1px solid var(--ul-border, #e3e7e4);
}

.avatar-fallback {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 56px;
  height: 56px;
  flex-shrink: 0;
  border-radius: 14px;
  background: var(--ul-primary, #0f6b58);
  color: #fff;
  font-size: 22px;
  font-weight: 700;
}

.avatar-meta {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.avatar-cta {
  font-size: 14px;
  font-weight: 650;
  color: var(--ul-text, #141c18);
}

.arrow {
  font-size: 20px;
  color: #9aa59f;
}

.quick-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 6px;
}

.quick-chips .ul-chip {
  height: 30px;
  padding: 0 10px;
  font-size: 11.5px;
}

.pwd-btn {
  border-color: #b8ddd3;
  color: var(--ul-primary, #0f6b58);
  font-weight: 600;
}
</style>

<style scoped src="../../components/refined-mobile.css"></style>
