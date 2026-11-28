<template>
  <view class="page ul-page profile-page">
    <CoreProductNav active="profile" :student="student" />

    <view class="profile-heading">
      <view><text class="ul-eyebrow">MY UNILINK</text><text class="ul-title">我的校园名片</text><text class="ul-subtitle">身份、信誉、能力和校园经历集中在这里。</text></view>
      <button class="ul-secondary refresh-btn" :disabled="loading" @click="load">{{ loading ? '刷新中…' : '↻ 刷新' }}</button>
    </view>

    <view v-if="loadError" class="ul-panel ul-state"><text class="ul-state-symbol">↻</text><text class="ul-state-title">个人资料暂时没加载出来</text><button class="ul-secondary" @click="load">重新加载</button></view>

    <template v-if="me">
      <view class="identity-card">
        <view class="identity-main">
          <view class="profile-avatar"><text>{{ nameInitial(me.nickname) }}</text><text class="verified-dot">✓</text></view>
          <view class="identity-copy">
            <text class="identity-name">{{ me.nickname }}</text>
            <text class="identity-school">{{ me.schoolName || '未绑定学校' }} · {{ me.identity === 'alumni' ? '校友' : '在校生' }}</text>
            <text v-if="educationText" class="identity-major">{{ educationText }}</text>
            <view class="identity-tags"><text class="ul-tag ul-tag--green">✓ 校园身份已认证</text><text class="ul-tag ul-tag--gray">实名仅后台可见</text></view>
          </view>
        </view>
        <view class="identity-actions"><button class="identity-preview" @click="previewVisible = true">预览公开名片</button><button class="identity-edit" @click="editingNickname = !editingNickname">{{ editingNickname ? '取消编辑' : '编辑昵称' }}</button></view>
      </view>

      <view v-if="editingNickname" class="ul-panel nickname-editor">
        <view><text class="ul-section-title">个人展示昵称</text><text class="ul-help">前台只展示昵称，认证实名不会公开。</text></view>
        <view class="nickname-form"><input v-model="nicknameInput" class="ul-input" maxlength="24" placeholder="输入新昵称"><button class="ul-primary" :disabled="savingNickname" @click="saveNickname">{{ savingNickname ? '保存中…' : '保存昵称' }}</button></view>
      </view>

      <view v-if="reliability" class="ul-panel reliability-card">
        <view class="section-head"><view><text class="ul-eyebrow">RELIABILITY</text><text class="ul-section-title">我的靠谱名片</text></view><text class="reliability-badge">{{ reliability.score >= 10 ? '✦ 已解锁靠谱置顶' : '每一次赴约都算数' }}</text></view>
        <view class="reliability-stats"><view><strong>{{ reliability.score }}</strong><text>靠谱值</text></view><view><strong>{{ reliability.successCount }}</strong><text>成功赴约</text></view><view><strong :class="{ muted: reliability.noShowCount === 0 }">{{ reliability.noShowCount }}</strong><text>缺席</text></view></view>
        <view class="reliability-footer"><text>本月请假豁免：{{ reliability.exemptAvailable ? '1 次可用' : '已使用' }}</text><button @click="open('/pages/activity/list?tab=history')">查看赴约记录 →</button></view>
      </view>

      <view v-if="pendingCount" class="attention-card" @click="open('/pages/activity/list?tab=pending')"><view class="attention-icon">!</view><view><text class="attention-title">{{ pendingCount }} 项需要你确认</text><text class="attention-copy">{{ student ? '岗位邀请、活动变更和赴约反馈集中处理' : '活动变更和赴约反馈集中处理' }}</text></view><text class="attention-arrow">→</text></view>

      <view v-if="student" class="ul-panel capability-card">
        <view class="section-head"><view><text class="ul-eyebrow">MY CAPABILITIES</text><text class="ul-section-title">技能与组队偏好</text></view><button class="text-action" @click="open('/pages/team/profile')">编辑技能卡</button></view>
        <template v-if="teamProfile">
          <view v-if="teamProfile.skillTags.length" class="skill-list"><text v-for="skill in teamProfile.skillTags.slice(0, 8)" :key="skill">{{ skill }}</text></view>
          <view class="capability-meta"><text>每周可投入 <strong>{{ teamProfile.weeklyHours || '待补充' }}{{ teamProfile.weeklyHours ? 'h' : '' }}</strong></text><text>目标赛事 <strong>{{ teamProfile.targetEvent || '待补充' }}</strong></text></view>
        </template>
        <view v-else class="capability-empty"><text>完善技能与目标赛事，系统才能推荐真正缺你的队伍。</text><button class="ul-primary" @click="open('/pages/team/profile')">完善技能卡</button></view>
      </view>

      <view v-else class="alumni-card"><view><text class="ul-eyebrow">BACK TO CAMPUS</text><text class="ul-section-title">我的回校计划</text><text class="ul-help">查看回校局和校园足迹，重新连接母校与同学。</text></view><view class="alumni-actions"><button @click="open('/pages/reunion/list')">回校局 →</button><button @click="open('/pages/map/list')">校园地图 →</button></view></view>

      <view class="profile-section-title"><view><text class="ul-eyebrow">MY CAMPUS ASSETS</text><text class="ul-section-title">我的校园资产</text></view></view>
      <view class="asset-grid">
        <button v-if="student" class="asset-card buddy-asset" @click="open('/pages/buddy/list?mode=mine')"><text class="asset-icon">◎</text><strong>我的搭子局</strong><text>{{ buddyPostCount }} 个发布</text><b>→</b></button>
        <button v-if="student" class="asset-card team-asset" @click="open('/pages/team/list?mode=mine')"><text class="asset-icon">◇</text><strong>我的队伍</strong><text>{{ teamCount }} 支队伍</text><b>→</b></button>
        <button class="asset-card activity-asset" @click="open('/pages/activity/list?tab=upcoming')"><text class="asset-icon">◷</text><strong>我的活动</strong><text>{{ upcomingCount }} 个即将开始</text><b>→</b></button>
        <button class="asset-card friend-asset" @click="open('/pages/chat/friends')"><text class="asset-icon">♧</text><strong>好友与申请</strong><text>{{ friendCount }} 位好友</text><b>→</b></button>
        <button v-if="!student" class="asset-card reunion-asset" @click="open('/pages/reunion/list')"><text class="asset-icon">⌂</text><strong>回校局</strong><text>查看我的校园重逢</text><b>→</b></button>
        <button class="asset-card map-asset" @click="open('/pages/map/list')"><text class="asset-icon">⌖</text><strong>地图与胶囊</strong><text>回看校园里的足迹</text><b>→</b></button>
      </view>

      <view class="profile-section-title"><view><text class="ul-eyebrow">ACCOUNT</text><text class="ul-section-title">账号与安全</text></view></view>
      <view class="account-list">
        <view class="account-row static-row"><text class="account-icon">✓</text><view><text>校园身份认证</text><text>{{ me.schoolName }} · 已认证</text></view><text class="account-status">有效</text></view>
        <button class="account-row" @click="open('/pages/chat/blocks')"><text class="account-icon">⊘</text><view><text>黑名单</text><text>管理无法联系你的用户</text></view><text class="account-arrow">→</text></button>
        <button class="account-row" @click="open('/pages/group/list')"><text class="account-icon">♧</text><view><text>我的群聊</text><text>查看活动与队伍群组</text></view><text class="account-arrow">→</text></button>
        <view class="account-row static-row"><text class="account-icon">@</text><view><text>登录邮箱</text><text>{{ me.email }}</text></view><text class="account-status">仅自己可见</text></view>
      </view>
      <button class="logout-button" @click="logout">退出登录</button>
    </template>

    <view v-if="previewVisible && me" class="preview-mask" @click="previewVisible = false">
      <view class="public-card" @click.stop>
        <button class="preview-close" @click="previewVisible = false">×</button>
        <text class="public-kicker">UNILINK CAMPUS CARD</text>
        <view class="public-avatar">{{ nameInitial(me.nickname) }}</view>
        <text class="public-name">{{ me.nickname }}</text>
        <text class="public-school">{{ me.schoolName }} · {{ me.identity === 'alumni' ? '校友' : '在校生' }} · 已认证</text>
        <text v-if="educationText" class="public-major">{{ educationText }}</text>
        <view v-if="student && teamProfile?.skillTags.length" class="public-skills"><text v-for="skill in teamProfile.skillTags.slice(0, 5)" :key="skill">{{ skill }}</text></view>
        <view v-if="reliability" class="public-stats"><view><strong>{{ reliability.score }}</strong><text>靠谱值</text></view><view><strong>{{ reliability.successCount }}</strong><text>共同赴约</text></view><view><strong>{{ teamCount }}</strong><text>发起队伍</text></view></view>
        <text class="privacy-note">公开名片不会展示实名、邮箱、请假豁免、申请记录或树洞身份。</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import CoreProductNav from '@/components/CoreProductNav.vue'
import { listActivities, listNotices, type ActivityItem, type ActivityNotice } from '@/api/activity'
import { listBuddies, nameInitial } from '@/api/buddy'
import { listFriends } from '@/api/chat'
import { getPunctuality, type PunctualityProfile } from '@/api/punctuality'
import { getMyTeamProfile, listTeams, type TeamProfile } from '@/api/team'
import type { AuthUser } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { ensureCampus } from '../buddy/guard'

const store = useUserStore()
const me = ref<AuthUser | null>(null)
const reliability = ref<PunctualityProfile | null>(null)
const teamProfile = ref<TeamProfile | null>(null)
const notices = ref<ActivityNotice[]>([])
const activities = ref<ActivityItem[]>([])
const buddyPostCount = ref(0)
const teamCount = ref(0)
const friendCount = ref(0)
const loading = ref(false)
const loadError = ref(false)
const editingNickname = ref(false)
const savingNickname = ref(false)
const nicknameInput = ref('')
const previewVisible = ref(false)

const student = computed(() => me.value?.identity !== 'alumni')
const educationText = computed(() => [me.value?.college, me.value?.academy, me.value?.major].filter(Boolean).join(' · '))
const pendingCount = computed(() => {
  const taskKinds = student.value
    ? ['change', 'transfer', 'invitation', 'report', 'consultation', 'application']
    : ['change', 'transfer', 'report', 'consultation']
  return notices.value.filter(notice => notice.state === 'pending' && taskKinds.includes(notice.kind)).length
})
const upcomingCount = computed(() => activities.value.filter(activity => activity.participation === 'joined' && ['recruiting', 'ongoing'].includes(activity.phase)).length)

function open(url: string) { uni.navigateTo({ url }) }

async function load() {
  if (loading.value) return
  loading.value = true
  loadError.value = false
  try {
    const user = await ensureCampus()
    if (!user) return
    me.value = user
    nicknameInput.value = user.nickname
    const tasks: Promise<void>[] = [
      getPunctuality().then(value => { reliability.value = value }),
      listNotices().then(value => { notices.value = value }),
      listActivities().then(value => { activities.value = value }),
      listFriends(1).then(value => { friendCount.value = value.total }),
    ]
    if (user.identity === 'student') {
      tasks.push(
        getMyTeamProfile().then(value => { teamProfile.value = value }),
        listBuddies('mine', '', 1).then(value => { buddyPostCount.value = value.total }),
        listTeams('mine', '', 1).then(value => { teamCount.value = value.total }),
      )
    } else {
      teamProfile.value = null
      buddyPostCount.value = 0
      teamCount.value = 0
    }
    await Promise.allSettled(tasks)
  } catch (error) {
    loadError.value = true
    console.error(error)
  } finally {
    loading.value = false
  }
}

async function saveNickname() {
  const nickname = nicknameInput.value.trim()
  if (!nickname) { uni.showToast({ title: '昵称不能为空', icon: 'none' }); return }
  savingNickname.value = true
  try {
    await store.updateMeNickname(nickname)
    me.value = store.me
    editingNickname.value = false
    uni.showToast({ title: '昵称已更新', icon: 'none' })
  } catch (error) { console.error(error) } finally { savingNickname.value = false }
}

function logout() {
  uni.showModal({
    title: '退出登录',
    content: '退出后需要重新使用邮箱验证码登录。',
    success: result => {
      if (!result.confirm) return
      store.logout()
      uni.reLaunch({ url: '/pages/auth/login' })
    },
  })
}

onShow(load)
</script>

<style scoped>
@import '../buddy/buddy-ui.css';
.profile-page { max-width: 920px; }
.profile-heading, .section-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; }
.refresh-btn { flex-shrink: 0; min-height: 40px; font-size: 11px; }
.identity-card { padding: 25px 27px; border: 1px solid #dce6df; border-radius: 23px; background: linear-gradient(125deg, var(--ul-primary-soft, #dcefe4), #f8fbf8 65%, var(--ul-sun-soft, #fff0c9)); box-shadow: 0 15px 36px rgba(31, 67, 50, .075); }
.identity-main { display: flex; align-items: center; gap: 17px; }
.profile-avatar { position: relative; display: grid; place-items: center; width: 72px; height: 72px; flex-shrink: 0; color: #fff; background: linear-gradient(145deg, var(--ul-coral, #eb745f), var(--ul-sun, #e8ad3f)); border: 6px solid rgba(255, 255, 255, .76); border-radius: 24px; font-size: 28px; font-weight: 750; box-shadow: 0 12px 26px rgba(71, 91, 80, .12); }
.verified-dot { position: absolute; right: -7px; bottom: -7px; display: grid; place-items: center; width: 23px; height: 23px; color: #fff; background: var(--ul-blue, #4d83d1); border: 4px solid #eef5ed; border-radius: 50%; font-size: 10px; }
.identity-copy { min-width: 0; }
.identity-name, .identity-school, .identity-major { display: block; }
.identity-name { color: #1d4938; font-size: 24px; font-weight: 750; }
.identity-school { margin-top: 5px; color: #547064; font-size: 12px; }
.identity-major { margin-top: 3px; color: #718279; font-size: 10px; }
.identity-tags { display: flex; flex-wrap: wrap; gap: 7px; margin-top: 11px; }
.identity-actions { display: flex; gap: 9px; margin-top: 20px; }
.identity-actions button { min-height: 39px; margin: 0; padding: 0 15px; border-radius: 11px; font-size: 11px; }
.identity-actions button::after { border: 0; }
.identity-preview { color: #fff; background: var(--ul-primary, #247258); }
.identity-edit { color: #315f4d; background: rgba(255, 255, 255, .74); }
.nickname-editor { display: flex; align-items: center; justify-content: space-between; gap: 24px; }
.nickname-form { display: flex; gap: 9px; width: min(100%, 470px); }
.nickname-form .ul-input { flex: 1; min-width: 0; }
.nickname-form .ul-primary { flex-shrink: 0; }
.section-head { align-items: center; }
.reliability-card { border-top: 3px solid var(--ul-primary, #247258); }
.reliability-badge { padding: 5px 9px; color: var(--ul-primary, #247258); background: var(--ul-primary-soft, #dcefe4); border-radius: 999px; font-size: 9px; }
.reliability-stats { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); margin-top: 20px; }
.reliability-stats view { text-align: center; border-left: 1px solid var(--ul-border, #e1e7e2); }
.reliability-stats view:first-child { border-left: 0; }
.reliability-stats strong, .reliability-stats text { display: block; }
.reliability-stats strong { color: var(--ul-primary, #247258); font-size: 28px; }
.reliability-stats strong.muted { color: #8f9d95; }
.reliability-stats text { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 10px; }
.reliability-footer { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-top: 18px; padding-top: 14px; border-top: 1px solid var(--ul-border, #e1e7e2); color: var(--ul-text-soft, #627168); font-size: 10px; }
.reliability-footer button, .text-action { margin: 0; padding: 5px 0; color: var(--ul-primary, #247258); background: transparent; font-size: 11px; line-height: 1.5; }
.reliability-footer button::after, .text-action::after { border: 0; }
.attention-card { display: grid; grid-template-columns: auto 1fr auto; align-items: center; gap: 13px; padding: 16px 18px; border: 1px solid #efdfbc; border-radius: 17px; background: linear-gradient(105deg, #fff5dd, #fffdf7); }
.attention-icon { display: grid; place-items: center; width: 35px; height: 35px; color: #fff; background: var(--ul-coral, #eb745f); border-radius: 11px; font-weight: 750; }
.attention-title, .attention-copy { display: block; }
.attention-title { color: #644b1d; font-size: 13px; font-weight: 700; }
.attention-copy { margin-top: 3px; color: #8b7650; font-size: 10px; }
.attention-arrow { color: #a87820; font-size: 20px; }
.capability-card { box-shadow: none; }
.skill-list { display: flex; flex-wrap: wrap; gap: 7px; margin-top: 16px; }
.skill-list text { padding: 5px 9px; color: var(--ul-primary, #247258); background: var(--ul-primary-soft, #dcefe4); border-radius: 999px; font-size: 10px; }
.capability-meta { display: flex; flex-wrap: wrap; gap: 18px; margin-top: 16px; color: var(--ul-text-soft, #627168); font-size: 11px; }
.capability-meta strong { color: #334b3f; font-weight: 650; }
.capability-empty { display: flex; align-items: center; justify-content: space-between; gap: 18px; margin-top: 16px; color: var(--ul-text-soft, #627168); font-size: 11px; }
.capability-empty .ul-primary { flex-shrink: 0; }
.alumni-card { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding: 22px 24px; border-radius: 20px; background: linear-gradient(125deg, #fff3d6, #fffaf0); }
.alumni-actions { display: flex; gap: 8px; flex-shrink: 0; }
.alumni-actions button { min-height: 39px; margin: 0; color: #865f22; background: #fff; border-radius: 11px; font-size: 11px; }
.alumni-actions button::after { border: 0; }
.profile-section-title { margin-top: 6px; }
.asset-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 11px; }
.asset-card { position: relative; display: grid; grid-template-columns: auto 1fr auto; grid-template-rows: auto auto; align-items: center; column-gap: 11px; min-height: 92px; margin: 0; padding: 15px 17px; text-align: left; color: var(--ul-text, #17251e); background: #fff; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 16px; }
.asset-card::after { border: 0; }
.asset-icon { grid-row: 1 / 3; display: grid; place-items: center; width: 40px; height: 40px; color: var(--ul-primary, #247258); background: var(--ul-primary-soft, #dcefe4); border-radius: 13px; font-size: 19px; }
.asset-card strong { align-self: end; font-size: 13px; font-weight: 700; }
.asset-card > text:not(.asset-icon) { align-self: start; color: var(--ul-text-soft, #627168); font-size: 9px; }
.asset-card b { grid-column: 3; grid-row: 1 / 3; color: #84938b; font-size: 17px; font-weight: 500; }
.team-asset .asset-icon { color: var(--ul-blue, #4d83d1); background: var(--ul-blue-soft, #e2ebfb); }
.activity-asset .asset-icon { color: #9a6d1c; background: var(--ul-sun-soft, #fff0c9); }
.friend-asset .asset-icon { color: var(--ul-coral, #eb745f); background: #ffebe5; }
.account-list { overflow: hidden; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 17px; background: #fff; }
.account-row { display: grid; grid-template-columns: 34px minmax(0, 1fr) auto; align-items: center; gap: 11px; width: 100%; min-height: 62px; margin: 0; padding: 10px 16px; text-align: left; color: var(--ul-text, #17251e); background: transparent; border-top: 1px solid var(--ul-border, #e1e7e2); border-radius: 0; box-sizing: border-box; }
.account-row:first-child { border-top: 0; }
.account-row::after { border: 0; }
.account-icon { display: grid; place-items: center; width: 31px; height: 31px; color: var(--ul-primary, #247258); background: var(--ul-primary-soft, #dcefe4); border-radius: 10px; font-size: 13px; }
.account-row view { min-width: 0; }
.account-row view text { display: block; }
.account-row view text:first-child { color: #31463b; font-size: 12px; font-weight: 650; }
.account-row view text:last-child { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 9px; overflow-wrap: anywhere; }
.account-status { color: #809087; font-size: 9px; }
.account-arrow { color: var(--ul-primary, #247258); }
.logout-button { width: 100%; min-height: 44px; margin: 1px 0 10px; color: #ba5c55; background: transparent; font-size: 12px; }
.logout-button::after { border-color: #efd8d2; border-radius: 13px; }
.preview-mask { position: fixed; inset: 0; z-index: 80; display: flex; align-items: center; justify-content: center; padding: 22px; box-sizing: border-box; background: rgba(21, 36, 29, .55); backdrop-filter: blur(8px); }
.public-card { position: relative; width: min(100%, 390px); padding: 30px 26px 25px; box-sizing: border-box; border-radius: 27px; background: linear-gradient(145deg, #f7fbf7, #edf6ef 65%, #fff3d6); box-shadow: 0 30px 80px rgba(10, 33, 23, .24); text-align: center; }
.preview-close { position: absolute; top: 13px; right: 13px; width: 35px; height: 35px; margin: 0; padding: 0; color: #6e7f76; background: rgba(255,255,255,.72); border-radius: 50%; font-size: 20px; line-height: 35px; }
.preview-close::after { border: 0; }
.public-kicker { color: var(--ul-primary, #247258); font-size: 9px; letter-spacing: 1.5px; }
.public-avatar { display: grid; place-items: center; width: 70px; height: 70px; margin: 20px auto 0; color: #fff; background: linear-gradient(145deg, var(--ul-coral, #eb745f), var(--ul-sun, #e8ad3f)); border: 6px solid #fff; border-radius: 24px; font-size: 28px; font-weight: 750; }
.public-name, .public-school, .public-major { display: block; }
.public-name { margin-top: 12px; color: #204b3a; font-size: 22px; font-weight: 750; }
.public-school { margin-top: 5px; color: #557267; font-size: 11px; }
.public-major { margin-top: 3px; color: #75877e; font-size: 9px; }
.public-skills { display: flex; flex-wrap: wrap; justify-content: center; gap: 6px; margin-top: 16px; }
.public-skills text { padding: 5px 8px; color: var(--ul-primary, #247258); background: var(--ul-primary-soft, #dcefe4); border-radius: 999px; font-size: 9px; }
.public-stats { display: grid; grid-template-columns: repeat(3, 1fr); margin-top: 20px; padding: 14px 0; border-top: 1px solid #dce7df; border-bottom: 1px solid #dce7df; }
.public-stats strong, .public-stats text { display: block; }
.public-stats strong { color: var(--ul-primary, #247258); font-size: 20px; }
.public-stats text { margin-top: 3px; color: #76877e; font-size: 9px; }
.privacy-note { display: block; margin-top: 16px; color: #7b8b83; font-size: 9px; line-height: 1.7; }
@media (max-width: 600px) {
  .profile-heading, .nickname-editor, .alumni-card { align-items: stretch; flex-direction: column; }
  .identity-card { padding: 21px 18px; }
  .profile-avatar { width: 62px; height: 62px; border-radius: 21px; }
  .identity-name { font-size: 21px; }
  .nickname-form { width: 100%; }
  .reliability-stats strong { font-size: 23px; }
  .capability-empty { align-items: stretch; flex-direction: column; }
  .alumni-actions { width: 100%; }
  .alumni-actions button { flex: 1; }
  .asset-grid { grid-template-columns: minmax(0, 1fr); }
  .attention-copy { padding-right: 4px; }
  .account-status { max-width: 88px; text-align: right; }
}
</style>
