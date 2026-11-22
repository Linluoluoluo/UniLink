<template>
  <view class="page ul-page detail-page">
    <view v-if="loadError" class="ul-panel ul-state">
      <text class="ul-state-symbol">↻</text>
      <text class="ul-state-title">队伍加载失败</text>
      <button class="ul-secondary" @click="load">重新加载</button>
    </view>
    <template v-else-if="team">
      <view class="ul-page-header">
        <view>
          <view class="head-tags">
            <text class="ul-tag">{{ team.competitionName }}</text>
            <text class="ul-tag" :class="team.status === 'closed' ? 'ul-tag--gray' : 'ul-tag--green'">{{ statusLabel(team) }}</text>
          </view>
          <text class="ul-title">{{ team.name }}</text>
          <text class="ul-help">每周 {{ team.weeklyHours || '待商议' }} 小时 · 持续 {{ team.durationWeeks || '待商议' }} 周 · 招募截至 {{ team.recruitDeadline || '未设定' }}</text><text v-if="team.intro" class="ul-subtitle">{{ team.intro }}</text>
        </view>
      </view>

      <view class="ul-panel">
        <text class="ul-section-title">结构化缺口</text>
        <text class="ul-help">缺口补满时，队伍会自动停止招募。</text>
        <view class="gap-list">
          <view v-for="gap in team.gaps" :key="gap.id" class="gap-block">
            <view class="ul-row gap-head">
              <text class="gap-tag">缺 {{ gap.tagName }} · {{ gap.filled }} 已加入 / {{ gap.reserved }} 预留 / {{ gap.count }} 总名额</text>
              <text class="ul-muted">{{ gap.count - gap.filled - gap.reserved > 0 ? `还差 ${gap.count - gap.filled - gap.reserved} 位` : '已补满' }}</text>
            </view>
            <text v-if="gap.note" class="gap-note">{{ gap.note }}</text>
            <view class="ul-progress"><view class="ul-progress-fill" :style="{ width: `${Math.min(gap.filled / gap.count * 100, 100)}%` }" /></view>
          </view>
        </view>
      </view>

      <view class="ul-panel">
        <view class="ul-row"><text class="ul-section-title">成员 · {{ team.members.length }}</text><text class="ul-muted">还缺 {{ team.openSlots }} 位</text></view>
        <view class="member-list">
          <view v-for="member in team.members" :key="member.userId" class="member-row">
            <text class="ul-avatar">{{ nameInitial(member.nickname) }}</text>
            <view class="member-info">
              <text class="member-name">{{ member.nickname }}</text>
              <text class="ul-muted">{{ member.owner ? '队长' : '队员' }}</text>
            </view>
          </view>
        </view>
      </view>

      <view v-if="team.owner && applications.length" class="ul-panel">
        <text class="ul-section-title">待审批申请 · {{ applications.length }}</text>
        <text class="ul-help">申请以技能卡片展示，通过后发送岗位邀请，申请者确认后才入队。</text>
        <view class="application-list">
          <view v-for="application in applications" :key="application.id" class="application-card">
            <view class="ul-row">
              <view class="member-row">
                <text class="ul-avatar">{{ nameInitial(application.nickname) }}</text>
                <view class="member-info">
                  <text class="member-name">{{ application.nickname }}</text>
                  <text class="ul-muted">{{ beijingTime(application.createdAt) }} 申请</text>
                </view>
              </view>
              <text class="ul-tag ul-tag--amber">待审批</text>
            </view>
            <view class="skill-chips">
              <text v-for="skill in application.skillTags" :key="skill" class="ul-tag">{{ skill }}</text>
            </view>
            <text v-if="application.statement" class="application-statement">“{{ application.statement }}”</text>
            <text>意向岗位：{{ team.gaps.find(g => g.id === application.gapId)?.tagName }} · {{ application.availability }}</text><text v-if="application.portfolioUrl">作品：{{ application.portfolioUrl }}</text><button v-if="application.status === 'invited'" class="ul-secondary" @click="viewInvitation(application.id)">查看或撤回邀请</button><view v-else class="decision-row">
              <button class="ul-secondary decide-btn" :disabled="deciding" @click="decide(application, 'reject')">暂不通过</button>
              <button class="ul-primary decide-btn" :disabled="deciding" @click="decide(application, 'accept')">发送岗位邀请</button>
            </view>
          </view>
        </view>
      </view>

      <button v-if="team.joined" class="ul-secondary" @click="openTeamGroup">进入队伍群聊</button><button class="ul-secondary" @click="myInvites">查看岗位邀请与待办</button><button v-if="team.owner" class="ul-danger" @click="cancelTeam">取消队伍</button>
      <view class="action-panel">
        <button v-if="team.owner" class="ul-secondary action-btn" :disabled="refreshing" @click="load">{{ refreshing ? '刷新中…' : '↻ 刷新队伍' }}</button>
        <template v-else-if="student && !team.owner && team.status === 'recruiting'">
          <button class="ul-primary action-btn" @click="openApply">申请岗位或调整岗位</button>
        </template>
        <text v-else-if="team.joined && !team.owner" class="ul-muted joined-note">你已在队伍中</text>
        <text v-else-if="team.status === 'closed'" class="ul-muted joined-note">队伍已满员，停止招募</text>
        <button v-if="team.joined && !team.owner" class="ul-danger action-btn leave-btn" :disabled="leaving" @click="onLeave">{{ leaving ? '退出中…' : '退出队伍' }}</button>
      </view>

      <view v-if="applyVisible" class="apply-mask" @click="applyVisible = false">
        <view class="apply-sheet" @click.stop>
          <text class="ul-section-title">用哪几张技能卡申请？</text>
          <text class="ul-help">请选择具体岗位，之后需要你再次确认邀请。</text>
          <picker :range="team.gaps.map(g => g.tagName)" :value="gapIndex" @change="gapIndex = Number($event.detail.value)"><button class="ul-secondary">意向岗位：{{ team.gaps[gapIndex]?.tagName }}</button></picker>
          <input v-model="availability" class="ul-input" maxlength="200" placeholder="能承担什么、何时有空（必填）">
          <input v-model="portfolio" class="ul-input" maxlength="500" placeholder="作品链接 https://…（选填）">
          <view class="apply-skills">
            <button v-for="tag in tags" :key="tag.id" class="ul-chip" :class="{ 'is-active': pickedTags.includes(tag.name) }" @click="toggleTag(tag.name)">{{ tag.name }}</button>
          </view>
          <view class="ul-field">
            <text class="ul-label">给队长留言</text>
            <textarea v-model="statement" class="ul-input apply-textarea" maxlength="300" placeholder="例如：拿过省一，负责建模，时间充足" />
          </view>
          <button class="ul-primary" :disabled="applying || !pickedTags.length" @click="submitApply">{{ applying ? '提交中…' : '提交申请' }}</button>
        </view>
      </view>
    </template>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { request } from '@/utils/request'
import { onLoad, onShow } from '@dcloudio/uni-app'
import {
  applyTeam, beijingTime, decideTeamApplication, getTeam, leaveTeam, listSkillTags,
  listTeamApplications, nameInitial, statusLabel, type SkillTag, type Team, type TeamApplication,
} from '@/api/team'
import { ensureCampus } from '../buddy/guard'

const team = ref<Team | null>(null)
const applications = ref<TeamApplication[]>([])
const tags = ref<SkillTag[]>([])
const loadError = ref(false)
const refreshing = ref(false)
const deciding = ref(false)
const leaving = ref(false)
const applyVisible = ref(false)
const pickedTags = ref<string[]>([])
const statement = ref('')
const gapIndex = ref(0), availability = ref(''), portfolio = ref('')
const applying = ref(false)
const student = ref(false)
let teamId = ''
function viewInvitation(id: string) { uni.navigateTo({ url: `/pages/team/invitation?id=${id}` }) }
async function openTeamGroup() { try { const g = await request<{ id: string }>({ url: `/groups/from-team/${teamId}`, method: 'POST' }); uni.navigateTo({ url: `/pages/group/room?id=${g.id}` }) } catch (e) { console.error(e) } }
function myInvites() { uni.navigateTo({ url: '/pages/activity/list' }) }
function cancelTeam() { uni.showModal({ title: '取消队伍', content: '将关闭招募与未确认邀请，是否继续？', success: r => { if (r.confirm) request({ url: `/team/teams/${teamId}/cancel`, method: 'POST', data: { reason: '队长取消' } }).then(load).catch(e => console.error(e)) } }) }

async function load() {
  if (!teamId) return
  refreshing.value = true
  loadError.value = false
  try {
    team.value = await getTeam(teamId)
    if (team.value.owner) applications.value = await listTeamApplications(teamId)
  } catch (error) {
    loadError.value = true
    console.error(error)
  } finally { refreshing.value = false }
}

function openApply() {
  if (!tags.value.length) listSkillTags().then(rows => { tags.value = rows }).catch(error => console.error(error))
  applyVisible.value = true
}
function toggleTag(name: string) {
  pickedTags.value = pickedTags.value.includes(name)
    ? pickedTags.value.filter(item => item !== name)
    : [...pickedTags.value, name]
}
async function submitApply() {
  if (applying.value || !pickedTags.value.length) return
  applying.value = true
  try {
    if (!team.value || !availability.value.trim()) { uni.showToast({ title: '请说明空闲时间', icon: 'none' }); return }
    await applyTeam(teamId, pickedTags.value, statement.value.trim(), team.value.gaps[gapIndex.value].id, availability.value.trim(), portfolio.value.trim())
    uni.showToast({ title: '已提交，等待队长审批', icon: 'none' })
    applyVisible.value = false
  } catch (error) { console.error(error) } finally { applying.value = false }
}

async function decide(application: TeamApplication, action: 'accept' | 'reject') {
  if (deciding.value) return
  deciding.value = true
  try {
    await decideTeamApplication(teamId, application.userId, action)
    uni.showToast({ title: action === 'accept' ? '已发送岗位邀请，等待确认' : '已拒绝', icon: 'none' })
    await load()
  } catch (error) { console.error(error) } finally { deciding.value = false }
}

async function onLeave() {
  if (leaving.value) return
  leaving.value = true
  try {
    await leaveTeam(teamId)
    uni.showToast({ title: '已退出队伍', icon: 'none' })
    uni.redirectTo({ url: '/pages/team/list' })
  } catch (error) { console.error(error) } finally { leaving.value = false }
}

onLoad(options => { teamId = options?.id ?? '' })
onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  student.value = user.identity === 'student'
  await load()
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.page.ul-page.detail-page { max-width: 780px; }
.head-tags { display: flex; gap: 8px; margin-bottom: 12px; }
.gap-list, .member-list, .application-list { display: flex; flex-direction: column; gap: 14px; margin-top: 18px; }
.gap-block { display: flex; flex-direction: column; gap: 10px; }
.gap-head .gap-tag { color: #5a67c9; font-size: 13px; font-weight: 700; }
.gap-note { color: #8b96ab; font-size: 11px; overflow-wrap: anywhere; }
.member-row { display: flex; align-items: center; gap: 12px; min-width: 0; }
.member-info { min-width: 0; }
.member-name { display: block; color: #3d4a63; font-size: 14px; font-weight: 650; overflow-wrap: anywhere; }
.application-card { display: flex; flex-direction: column; gap: 12px; padding: 18px; border: 1px solid #e9edf4; border-radius: 14px; background: #fcfcfe; }
.skill-chips { display: flex; flex-wrap: wrap; gap: 8px; }
.application-statement { color: #6d7a92; font-size: 12px; line-height: 1.7; overflow-wrap: anywhere; }
.decision-row { display: flex; gap: 10px; }
.decide-btn { flex: 1; min-height: 42px; }
.action-panel { display: flex; gap: 12px; align-items: center; }
.action-btn { flex: 1; }
.leave-btn { display: flex; align-items: center; justify-content: center; min-height: 46px; padding: 0 22px; border: 1px solid #f5dce0; border-radius: 13px; font-size: 14px; font-weight: 600; }
.joined-note { flex: 1; text-align: center; }
.apply-mask { position: fixed; inset: 0; z-index: 50; display: flex; align-items: flex-end; justify-content: center; background: rgba(23, 30, 54, .45); }
.apply-sheet { width: 100%; max-width: 720px; max-height: 82vh; overflow-y: auto; display: flex; flex-direction: column; gap: 16px; padding: 26px 26px 34px; box-sizing: border-box; border-radius: 26px 26px 0 0; background: #fff; }
.apply-skills { display: flex; flex-wrap: wrap; gap: 9px; }
.apply-textarea { height: 108px; min-height: 108px; padding: 13px 15px; line-height: 1.8; }
@media (max-width: 600px) { .apply-sheet { padding: 22px 18px 30px; } }
</style>
