<template>
  <view class="page refined-page rf-plum ul-page detail-page">
    <view v-if="loadError" class="ul-panel ul-state">
      <view class="ul-state-symbol"><RecruitmentIcon name="refresh" /></view>
      <text class="ul-state-title">队伍加载失败</text>
      <button class="ul-secondary" @click="load">重新加载</button>
    </view>
    <template v-else-if="team">
      <view class="ul-page-header detail-hero">
        <view>
          <view class="head-tags">
            <text class="ul-tag">{{ team.category === 'research' ? '科研' : '竞赛' }} · {{ team.competitionName }}</text>
            <text class="ul-tag" :class="team.status === 'closed' ? 'ul-tag--gray' : 'ul-tag--green'">{{ statusLabel(team) }}</text>
          </view>
          <text class="ul-title">{{ team.name }}</text>
          <text v-if="team.intro" class="ul-subtitle hero-intro">{{ team.intro }}</text>
          <view class="commitment-grid">
            <view><text class="metric-label">每周投入</text><text class="metric-value">{{ team.weeklyHours ? `${team.weeklyHours}h` : '待商议' }}</text></view>
            <view><text class="metric-label">项目周期</text><text class="metric-value">{{ team.durationWeeks ? `${team.durationWeeks} 周` : '待商议' }}</text></view>
            <view><text class="metric-label">开放岗位</text><text class="metric-value metric-accent">{{ team.openSlots }}</text></view>
            <view><text class="metric-label">招募截止</text><text class="metric-value metric-date">{{ deadlineLabel(team.recruitDeadline) }}</text></view>
          </view>
        </view>
      </view>

      <view class="ul-panel role-panel">
        <view class="section-title-row"><view><text class="ul-section-title">岗位结构</text></view><text class="role-total">{{ team.openSlots }} 个开放名额</text></view>
        <view class="gap-list">
          <view v-for="gap in team.gaps" :key="gap.id" class="gap-block" :class="{ filled: gapRemaining(gap) === 0 }">
            <view class="gap-main">
              <view class="role-identity"><view class="role-symbol"><RecruitmentIcon name="tag" /></view><view><text class="gap-tag">{{ gap.tagName }}</text><text class="role-state">{{ gap.filled }} 已加入<template v-if="gap.reserved"> · {{ gap.reserved }} 待确认</template></text></view></view>
              <view class="role-count"><strong>{{ gapRemaining(gap) }}</strong><text>剩余名额</text></view>
            </view>
            <text class="responsibility-label">岗位说明</text>
            <text class="gap-note">{{ gap.note || '具体分工由队伍成员沟通确认。' }}</text>
            <view class="role-progress"><view :style="{ width: `${gapProgress(gap)}%` }" /></view>
            <button v-if="canApply(gap)" class="ul-primary apply-role" @click="openApply(gap)">申请这个岗位</button>
          </view>
        </view>
      </view>

      <view class="ul-panel">
        <button class="rf-disclosure" :aria-expanded="membersOpen" @click="membersOpen = !membersOpen">成员 · {{ team.members.length }}<text>{{ membersOpen ? '收起' : '查看 ›' }}</text></button>
        <view v-if="membersOpen" class="member-list">
          <view v-for="member in team.members" :key="member.userId" class="member-row">
            <UserAvatar :user-id="member.userId" :nickname="member.nickname" :size="36" />
            <view class="member-info">
              <text class="member-name">{{ member.nickname }}</text>
              <text class="ul-muted">{{ member.owner ? '队长' : '队员' }}</text>
            </view>
          </view>
        </view>
      </view>

      <view v-if="team.owner && applications.length" class="ul-panel">
        <text class="ul-section-title">待审批申请 · {{ applications.length }}</text>
        <view class="application-list">
          <view v-for="application in applications" :key="application.id" class="application-card">
            <view class="ul-row">
              <view class="member-row">
                <UserAvatar :user-id="application.userId" :nickname="application.nickname" :size="36" />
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

      <view v-if="team.owner" class="utility-actions"><button v-if="team.owner" class="ul-danger" @click="cancelTeam">取消队伍</button></view>
      <view v-if="team.owner || team.joined || team.status === 'closed'" class="action-panel">
        <button v-if="team.owner" class="ul-secondary action-btn" :disabled="refreshing" @click="load"><RecruitmentIcon name="refresh" />{{ refreshing ? '刷新中…' : '刷新队伍' }}</button>
        <text v-else-if="team.joined && !team.owner" class="ul-muted joined-note">你已在队伍中</text>
        <text v-else-if="team.status === 'closed'" class="ul-muted joined-note">队伍已满员，停止招募</text>
        <button v-if="team.joined && !team.owner" class="ul-danger action-btn leave-btn" :disabled="leaving" @click="onLeave">{{ leaving ? '退出中…' : '退出队伍' }}</button>
      </view>

      <view v-if="applyVisible && selectedGap" class="apply-mask" @click="applyVisible = false">
        <view class="apply-sheet" @click.stop>
          <text class="ul-section-title">申请 {{ selectedGap.tagName }} 岗位</text>
          <input v-model="availability" class="ul-input" maxlength="200" aria-label="分工与空闲时间" placeholder="能承担什么、何时有空（必填）">
          <input v-model="portfolio" class="ul-input" maxlength="500" aria-label="作品链接" placeholder="作品链接 https://…（选填）">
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
    <UserCardPopup />
  </view>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { computed, ref } from 'vue'
import { request } from '@/utils/request'
import { onLoad, onShow } from '@dcloudio/uni-app'
import {
  applyTeam, beijingTime, decideTeamApplication, getTeam, leaveTeam, listSkillTags,
  listTeamApplications, statusLabel, type SkillTag, type Team, type TeamApplication, type TeamGap,
} from '@/api/team'
import UserAvatar from '@/components/UserAvatar.vue'
import UserCardPopup from '@/components/UserCardPopup.vue'
import { ensureCampus } from '../buddy/guard'

const membersOpen = ref(false)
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
const appliedGapId = ref(''), availability = ref(''), portfolio = ref('')
const applying = ref(false)
const student = ref(false)
let teamId = ''
const selectedGap = computed(() => team.value?.gaps.find(gap => gap.id === appliedGapId.value))
function gapRemaining(gap: TeamGap) { return Math.max(gap.count - gap.filled - gap.reserved, 0) }
function canApply(gap: TeamGap) { return student.value && !team.value?.owner && team.value?.status === 'recruiting' && gapRemaining(gap) > 0 }
function gapProgress(gap: TeamGap) { return gap.count > 0 ? Math.min((gap.filled + gap.reserved) / gap.count * 100, 100) : 0 }
function deadlineLabel(value: string | null) { return value ? value.slice(5, 10).replace('-', '/') : '未设定' }
function viewInvitation(id: string) { uni.navigateTo({ url: `/pages/team/invitation?id=${id}` }) }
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

function openApply(gap: TeamGap) {
  if (!canApply(gap)) return
  appliedGapId.value = gap.id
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
  const gap = selectedGap.value
  if (!gap || !canApply(gap)) return
  applying.value = true
  try {
    if (!availability.value.trim()) { uni.showToast({ title: '请说明空闲时间', icon: 'none' }); return }
    await applyTeam(teamId, pickedTags.value, statement.value.trim(), gap.id, availability.value.trim(), portfolio.value.trim())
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
.detail-hero { padding: 26px; border: 1px solid #e0e7e2; border-radius: 22px; background: linear-gradient(135deg, #fff 0%, #f2f7f3 100%); box-shadow: 0 14px 36px rgba(34, 70, 54, .06); }
.head-tags { display: flex; gap: 8px; margin-bottom: 12px; }
.hero-intro { max-width: 650px; margin-top: 10px; }
.commitment-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); margin-top: 23px; padding-top: 19px; border-top: 1px solid #dde6e0; }
.commitment-grid > view { padding: 0 17px; border-left: 1px solid #dde6e0; }
.commitment-grid > view:first-child { padding-left: 0; border-left: 0; }
.metric-label, .metric-value { display: block; }
.metric-label { color: #77847d; font-size: 10px; }
.metric-value { margin-top: 5px; color: #30473b; font-size: 17px; font-weight: 720; }
.metric-accent { color: var(--ul-coral, #eb745f); }
.metric-date { font-size: 14px; }
.section-title-row, .gap-main, .role-identity { display: flex; align-items: center; }
.section-title-row { justify-content: space-between; gap: 16px; }
.section-title-row .ul-section-title { display: block; margin-top: 3px; }
.role-total { padding: 6px 10px; color: var(--ul-primary, #247258); background: #edf5f0; border-radius: 999px; font-size: 10px; }
.gap-list, .member-list, .application-list { display: flex; flex-direction: column; gap: 14px; margin-top: 18px; }
.gap-block { position: relative; display: flex; flex-direction: column; gap: 9px; padding: 17px 18px; overflow: hidden; border: 1px solid #e1e7e3; border-radius: 15px; background: #fbfcfb; }
.gap-block.filled { opacity: .58; }
.gap-main { justify-content: space-between; gap: 15px; }
.role-identity { min-width: 0; gap: 10px; }
.role-symbol { display: flex; align-items: center; justify-content: center; width: 32px; height: 32px; flex-shrink: 0; color: #fff; background: var(--ul-blue, #4d83d1); border-radius: 10px; }
.gap-tag, .role-state { display: block; }
.gap-tag { color: #32473d; font-size: 14px; font-weight: 700; }
.role-state { margin-top: 3px; color: #869089; font-size: 10px; }
.role-count { flex-shrink: 0; text-align: right; }
.role-count strong, .role-count text { display: block; }
.role-count strong { color: var(--ul-coral, #eb745f); font-size: 20px; }
.role-count text { color: #8a958f; font-size: 9px; }
.responsibility-label { margin-top: 3px; color: #6f7e76; font-size: 9px; letter-spacing: .6px; }
.gap-note { color: #64736b; font-size: 11px; line-height: 1.65; overflow-wrap: anywhere; }
.role-progress { position: absolute; right: 0; bottom: 0; left: 0; height: 3px; background: #edf1ee; }
.role-progress view { height: 100%; background: var(--ul-primary, #247258); }
.member-row { display: flex; align-items: center; gap: 12px; min-width: 0; }
.member-info { min-width: 0; }
.member-name { display: block; color: #3d4a63; font-size: 14px; font-weight: 650; overflow-wrap: anywhere; }
.application-card { display: flex; flex-direction: column; gap: 12px; padding: 18px; border: 1px solid #e9edf4; border-radius: 14px; background: #fcfcfe; }
.skill-chips { display: flex; flex-wrap: wrap; gap: 8px; }
.application-statement { color: #6d7a92; font-size: 12px; line-height: 1.7; overflow-wrap: anywhere; }
.decision-row { display: flex; gap: 10px; }
.decide-btn { flex: 1; min-height: 42px; }
.utility-actions { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.utility-actions button { width: 100%; }
.action-panel { position: sticky; bottom: 12px; z-index: 10; display: flex; gap: 12px; align-items: center; padding: 10px; border: 1px solid rgba(220, 229, 223, .9); border-radius: 17px; background: rgba(255, 255, 255, .9); box-shadow: 0 13px 35px rgba(29, 57, 44, .13); backdrop-filter: blur(14px); }
.action-btn { flex: 1; }
.leave-btn { display: flex; align-items: center; justify-content: center; min-height: 46px; padding: 0 22px; border: 1px solid #f5dce0; border-radius: 13px; font-size: 14px; font-weight: 600; }
.joined-note { flex: 1; text-align: center; }
.apply-role { min-height: 40px; margin-top: 12px; background: #966016; }
.apply-mask { position: fixed; inset: 0; z-index: 50; display: flex; align-items: flex-end; justify-content: center; background: rgba(23, 30, 54, .45); }
.apply-sheet { width: 100%; max-width: 720px; max-height: 82vh; overflow-y: auto; display: flex; flex-direction: column; gap: 16px; padding: 26px 26px 34px; box-sizing: border-box; border-radius: 26px 26px 0 0; background: #fff; }
.apply-skills { display: flex; flex-wrap: wrap; gap: 9px; }
.apply-textarea { height: 108px; min-height: 108px; padding: 13px 15px; line-height: 1.8; }
@media (max-width: 600px) {
  .detail-hero { padding: 20px 18px; }
  .commitment-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 15px 0; }
  .commitment-grid > view:nth-child(3) { padding-left: 0; border-left: 0; }
  .utility-actions { grid-template-columns: 1fr; }
  .action-panel { bottom: 8px; }
  .apply-sheet { padding: 22px 18px 30px; }
}
</style>

<style scoped src="../../components/refined-mobile.css"></style>
