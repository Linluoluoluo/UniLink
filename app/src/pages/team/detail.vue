<template>
  <view class="td-page team-detail">
    <view v-if="loadError" class="td-block">
      <t-empty icon="error-circle" description="队伍加载失败" />
      <view class="td-actions"><t-button variant="outline" @click="load">重新加载</t-button></view>
    </view>
    <template v-else-if="team">
      <view class="hero">
        <view class="td-tags">
          <t-tag size="small" variant="light" theme="primary">{{ team.category === 'research' ? '科研' : '竞赛' }} · {{ team.competitionName }}</t-tag>
          <t-tag size="small" variant="light" :theme="team.status === 'closed' ? 'default' : 'success'">{{ statusLabel(team) }}</t-tag>
        </view>
        <text class="hero-title">{{ team.name }}</text>
        <text v-if="team.intro" class="hero-intro">{{ team.intro }}</text>
        <view class="hero-metrics">
          <view><text class="metric-value">{{ team.weeklyHours ? `${team.weeklyHours}h` : '待商议' }}</text><text class="td-muted">每周投入</text></view>
          <view><text class="metric-value">{{ team.durationWeeks ? `${team.durationWeeks} 周` : '待商议' }}</text><text class="td-muted">项目周期</text></view>
          <view><text class="metric-value is-accent">{{ team.openSlots }}</text><text class="td-muted">开放岗位</text></view>
          <view><text class="metric-value">{{ deadlineLabel(team.recruitDeadline) }}</text><text class="td-muted">招募截止</text></view>
        </view>
      </view>

      <text class="td-section-title">岗位结构 · {{ team.openSlots }} 个开放名额</text>
      <view v-for="gap in team.gaps" :key="gap.id" class="td-card gap-card" :class="{ 'is-filled': gapRemaining(gap) === 0 }">
        <view class="td-row">
          <text class="td-subtitle">{{ gap.tagName }}</text>
          <view class="td-spacer" />
          <t-tag size="small" variant="light" :theme="gapRemaining(gap) ? 'success' : 'default'">剩余 {{ gapRemaining(gap) }}</t-tag>
        </view>
        <text class="td-muted">{{ gap.filled }} 已加入<template v-if="gap.reserved"> · {{ gap.reserved }} 待确认</template></text>
        <text class="gap-note">{{ gap.note || '具体分工由队伍成员沟通确认。' }}</text>
        <t-progress :percentage="gapProgress(gap)" :label="false" stroke-width="4px" />
        <t-button v-if="canApply(gap)" theme="primary" block @click="openApply(gap)">申请这个岗位</t-button>
      </view>

      <t-cell-group theme="card" class="group">
        <t-cell :title="`成员 · ${team.members.length}`" :note="membersOpen ? '收起' : '查看'" arrow hover @click="membersOpen = !membersOpen" />
        <template v-if="membersOpen">
          <t-cell v-for="member in team.members" :key="member.userId" :title="member.nickname" :description="member.owner ? '队长' : '队员'">
            <template #left-icon><UserAvatar :user-id="member.userId" :nickname="member.nickname" :size="36" /></template>
          </t-cell>
        </template>
      </t-cell-group>

      <template v-if="team.owner && applications.length">
        <text class="td-section-title">待审批申请 · {{ applications.length }}</text>
        <view v-for="application in applications" :key="application.id" class="td-card application">
          <view class="td-row">
            <UserAvatar :user-id="application.userId" :nickname="application.nickname" :size="36" />
            <view class="application-who"><text class="td-subtitle">{{ application.nickname }}</text><text class="td-muted">{{ beijingTime(application.createdAt) }} 申请</text></view>
            <view class="td-spacer" />
            <t-tag size="small" variant="light" theme="warning">待审批</t-tag>
          </view>
          <view class="td-tags"><t-tag v-for="skill in application.skillTags" :key="skill" size="small" variant="light">{{ skill }}</t-tag></view>
          <text v-if="application.statement" class="application-statement">“{{ application.statement }}”</text>
          <text class="td-muted">意向岗位：{{ team.gaps.find(g => g.id === application.gapId)?.tagName }} · {{ application.availability }}</text>
          <text v-if="application.portfolioUrl" class="td-muted">作品：{{ application.portfolioUrl }}</text>
          <t-button v-if="application.status === 'invited'" variant="outline" block @click="viewInvitation(application.id)">查看或撤回邀请</t-button>
          <view v-else class="decision-row">
            <t-button variant="outline" :disabled="deciding" @click="decide(application, 'reject')">暂不通过</t-button>
            <t-button theme="primary" :disabled="deciding" @click="decide(application, 'accept')">发送岗位邀请</t-button>
          </view>
        </view>
      </template>

      <view v-if="team.owner || team.joined || team.status === 'closed'" class="td-actions">
        <t-button v-if="team.owner" variant="outline" icon="refresh" :loading="refreshing" @click="load">刷新队伍</t-button>
        <t-button v-if="team.owner" theme="danger" variant="outline" @click="cancelTeam">取消队伍</t-button>
        <text v-if="team.joined && !team.owner" class="td-muted status-note">你已在队伍中</text>
        <text v-else-if="!team.owner && team.status === 'closed'" class="td-muted status-note">队伍已满员，停止招募</text>
        <t-button v-if="team.joined && !team.owner" theme="danger" variant="outline" :loading="leaving" @click="onLeave">退出队伍</t-button>
      </view>

      <t-popup :visible="applyVisible && !!selectedGap" placement="bottom" @visible-change="onApplyVisible">
        <view v-if="selectedGap" class="apply-sheet">
          <text class="td-title">申请 {{ selectedGap.tagName }} 岗位</text>
          <t-input v-model:value="availability" label="分工与时间" :maxlength="200" placeholder="能承担什么、何时有空（必填）" />
          <t-input v-model:value="portfolio" label="作品链接" :maxlength="500" placeholder="https://…（选填）" />
          <text class="td-muted">技能标签</text>
          <view class="td-tags">
            <t-tag v-for="tag in tags" :key="tag.id" :variant="pickedTags.includes(tag.name) ? 'light' : 'outline'" :theme="pickedTags.includes(tag.name) ? 'primary' : 'default'" @click="toggleTag(tag.name)">{{ tag.name }}</t-tag>
          </view>
          <t-textarea v-model:value="statement" label="给队长留言" :maxlength="300" indicator placeholder="例如：拿过省一，负责建模，时间充足" :autosize="{ minHeight: 80 }" />
          <t-button theme="primary" block :disabled="applying || !pickedTags.length" :loading="applying" @click="submitApply">提交申请</t-button>
        </view>
      </t-popup>
    </template>
    <UserCardPopup />
  </view>
</template>

<script setup lang="ts">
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
function onApplyVisible(context: { visible: boolean }) { applyVisible.value = context.visible }
</script>

<style scoped>
.hero { display: flex; flex-direction: column; gap: 8px; padding: 20px 16px; background: var(--td-bg-color-container); }
.hero-title { color: var(--td-text-color-primary); font: var(--td-font-headline-small); }
.hero-intro { color: var(--td-text-color-secondary); font: var(--td-font-body-medium); white-space: pre-wrap; }
.hero-metrics { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 8px; margin-top: 8px; }
.hero-metrics > view { display: flex; flex-direction: column; gap: 2px; padding: 10px 8px; border-radius: var(--td-radius-default); background: var(--td-bg-color-secondarycontainer); text-align: center; }
.metric-value { color: var(--td-text-color-primary); font: var(--td-font-title-medium); }
.metric-value.is-accent { color: var(--td-brand-color); }
.gap-card { display: flex; flex-direction: column; gap: 8px; }
.gap-card.is-filled { opacity: .7; }
.gap-note { color: var(--td-text-color-primary); font: var(--td-font-body-medium); }
.group { display: block; margin-top: 12px; }
.application { display: flex; flex-direction: column; gap: 8px; }
.application-who { display: flex; flex-direction: column; min-width: 0; }
.application-statement { color: var(--td-text-color-primary); font: var(--td-font-body-medium); }
.decision-row { display: flex; gap: 8px; }
.decision-row > * { flex: 1; }
.status-note { align-self: center; text-align: center; }
.apply-sheet { box-sizing: border-box; display: flex; flex-direction: column; gap: 12px; max-height: 80vh; padding: 20px 16px calc(16px + env(safe-area-inset-bottom, 0px)); overflow-y: auto; border-radius: 12px 12px 0 0; background: var(--td-bg-color-container); }
@media (max-width: 360px) { .hero-metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
</style>
