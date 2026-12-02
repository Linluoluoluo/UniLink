<template>
  <view class="td-page profile-page">
    <view v-if="loadError" class="td-block">
      <t-empty icon="error-circle" description="个人资料暂时没加载出来" />
      <view class="td-actions"><t-button variant="outline" @click="load">重新加载</t-button></view>
    </view>

    <template v-if="me">
      <view class="profile-head">
        <view class="profile-avatar" @click="open('/pages/profile/edit')">
          <t-avatar :image="me.avatar || ''" size="64px">{{ me.avatar ? '' : nameInitial(me.nickname) }}</t-avatar>
        </view>
        <view class="profile-who">
          <text class="profile-name">{{ me.nickname }}</text>
          <text class="td-muted">{{ me.schoolName || '未绑定学校' }} · 在校生</text>
          <text v-if="educationText" class="td-muted">{{ educationText }}</text>
          <view class="td-tags profile-tags">
            <t-tag size="small" variant="light" theme="success" icon="check-circle">校园身份已认证</t-tag>
            <t-tag size="small" variant="light" :theme="me.hasPassword ? 'default' : 'warning'">{{ me.hasPassword ? '已设密码' : '未设密码' }}</t-tag>
          </view>
        </view>
      </view>
      <view class="td-actions profile-actions">
        <t-button variant="outline" @click="previewVisible = true">预览公开名片</t-button>
        <t-button theme="primary" @click="open('/pages/profile/edit')">编辑资料与密码</t-button>
      </view>

      <t-cell-group v-if="student" theme="card" title="技能与组队偏好" class="group">
        <t-cell :title="teamProfile ? (teamProfile.skillTags.slice(0, 6).join('、') || '还没有技能标签') : '待添加技能和目标赛事'" :description="teamProfile ? `每周可投入 ${teamProfile.weeklyHours ? teamProfile.weeklyHours + 'h' : '待补充'} · 目标赛事 ${teamProfile.targetEvent || '待补充'}` : '完善后可被队伍按技能匹配'" :note="teamProfile ? '编辑' : '去完善'" arrow hover @click="open('/pages/team/profile')" />
      </t-cell-group>

      <t-cell-group theme="card" title="账号与安全" class="group">
        <t-cell title="个人资料与登录密码" description="修改头像、院系年级、设置或更新密码" left-icon="edit" arrow hover @click="open('/pages/profile/edit')" />
        <t-cell title="校园身份认证" :description="`${me.schoolName} · 已认证`" left-icon="verified" note="有效" />
        <t-cell title="主题颜色" left-icon="palette" :note="themeLabels[themeMode]" arrow hover @click="chooseTheme" />
        <t-cell title="黑名单" description="管理无法联系你的用户" left-icon="user-blocked" arrow hover @click="open('/pages/chat/blocks')" />
        <t-cell title="社区公约与隐私政策" description="《社区公约》《隐私政策》《同伴公约》" left-icon="file" arrow hover @click="open('/pages/license/index')" />
        <t-cell title="登录邮箱" :description="me.email" left-icon="mail" note="仅自己可见" />
      </t-cell-group>
      <view class="td-actions"><t-button theme="danger" variant="outline" block @click="logout">退出登录</t-button></view>
    </template>

    <t-popup :visible="previewVisible && !!me" placement="center" @visible-change="onPreviewVisible">
      <view v-if="me" class="public-card">
        <t-avatar :image="me.avatar || ''" size="72px">{{ me.avatar ? '' : nameInitial(me.nickname) }}</t-avatar>
        <text class="public-name">{{ me.nickname }}</text>
        <text class="td-muted">{{ me.schoolName }} · 在校生 · 已认证</text>
        <text v-if="educationText" class="td-muted">{{ educationText }}</text>
        <view v-if="student && teamProfile?.skillTags.length" class="td-tags public-skills">
          <t-tag v-for="skill in teamProfile.skillTags.slice(0, 5)" :key="skill" size="small" variant="light">{{ skill }}</t-tag>
        </view>
        <view v-if="student" class="public-stat"><text class="public-stat-number">{{ teamCount }}</text><text class="td-muted">发起队伍</text></view>
        <text class="td-muted public-note">公开名片不会展示实名、邮箱、申请记录或树洞身份。</text>
        <t-button block variant="outline" @click="previewVisible = false">关闭</t-button>
      </view>
    </t-popup>
    <CoreProductNav v-if="me" active="profile" :student="student" />
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import CoreProductNav from '@/components/CoreProductNav.vue'
import { nameInitial } from '@/api/buddy'
import { getMyTeamProfile, listTeams, type TeamProfile } from '@/api/team'
import type { AuthUser } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { getThemeMode, setThemeMode, themeLabels, themeModes } from '@/utils/theme'
import { ensureCampus } from '../buddy/guard'

const store = useUserStore()
const me = ref<AuthUser | null>(null)
const teamProfile = ref<TeamProfile | null>(null)
const teamCount = ref(0)
const loading = ref(false)
const loadError = ref(false)
const previewVisible = ref(false)
const themeMode = ref(getThemeMode())

function chooseTheme() {
  uni.showActionSheet({
    itemList: themeModes.map(mode => themeLabels[mode]),
    success: ({ tapIndex }) => {
      const mode = themeModes[tapIndex]
      if (!mode) return
      themeMode.value = mode
      setThemeMode(mode)
    },
  })
}

const student = computed(() => me.value?.identity !== 'alumni')
const educationText = computed(() =>
  [me.value?.grade, me.value?.college, me.value?.academy, me.value?.major]
    .filter(Boolean)
    .join(' · '),
)

function onPreviewVisible(context: { visible: boolean }) { previewVisible.value = context.visible }
function open(url: string) {
  uni.navigateTo({ url })
}

async function load() {
  if (loading.value) return
  loading.value = true
  loadError.value = false
  try {
    const user = await ensureCampus()
    if (!user) return
    me.value = user
    if (user.identity === 'student') {
      await Promise.allSettled([
        getMyTeamProfile().then((value) => {
          teamProfile.value = value
        }),
        listTeams('mine', '', 1).then((value) => {
          teamCount.value = value.total
        }),
      ])
    } else {
      teamProfile.value = null
      teamCount.value = 0
    }
  } catch (error) {
    loadError.value = true
    console.error(error)
  } finally {
    loading.value = false
  }
}

function logout() {
  uni.showModal({
    title: '退出登录',
    content: '确定退出当前账号吗？',
    success: (result) => {
      if (!result.confirm) return
      store.logout()
      uni.reLaunch({ url: '/pages/auth/login' })
    },
  })
}

onShow(load)
</script>

<style scoped>
.profile-page { padding-bottom: 0; }
.profile-head { display: flex; align-items: center; gap: 16px; padding: 24px 16px 8px; background: var(--td-bg-color-container); }
.profile-avatar { flex: none; cursor: pointer; }
.profile-avatar :deep(.t-avatar) { color: var(--td-brand-color); background-color: var(--td-brand-color-light); font-size: 26px; font-weight: 600; }
.profile-who { display: flex; flex: 1; flex-direction: column; gap: 2px; min-width: 0; }
.profile-name { color: var(--td-text-color-primary); font: var(--td-font-title-large); }
.profile-tags { margin-top: 6px; }
.profile-actions { margin: 0; padding: 12px 16px 16px; background: var(--td-bg-color-container); }
.group { display: block; margin-top: 12px; }
.public-card { box-sizing: border-box; display: flex; flex-direction: column; align-items: center; gap: 6px; width: 300px; padding: 24px 20px 20px; border-radius: var(--td-radius-extra-large, 12px); background: var(--td-bg-color-container); text-align: center; }
.public-card :deep(.t-avatar) { color: var(--td-brand-color); background-color: var(--td-brand-color-light); font-size: 28px; font-weight: 600; }
.public-name { margin-top: 6px; color: var(--td-text-color-primary); font: var(--td-font-title-large); }
.public-skills { justify-content: center; margin-top: 4px; }
.public-stat { display: flex; flex-direction: column; align-items: center; margin-top: 8px; }
.public-stat-number { color: var(--td-text-color-primary); font: var(--td-font-headline-small); }
.public-note { margin: 8px 0 12px; }
</style>
