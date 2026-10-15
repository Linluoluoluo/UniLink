<template>
  <view class="page ul-page">
    <view class="ul-page-header">
      <view>
        <text class="ul-eyebrow">UNILINK · 组队科研</text>
        <text class="ul-title">为下一场比赛，找到对的人</text>
        <text class="ul-subtitle">结构化缺口让招募一目了然：「缺一个会建模的」。</text>
      </view>
      <view class="header-actions">
        <button class="ul-secondary header-btn" @click="goProfile">我的技能卡</button>
        <button v-if="student" class="ul-primary header-btn" @click="goCreate">＋ 发起组队</button>
      </view>
    </view>
    <view class="list-controls">
      <view class="ul-row control-top">
        <view class="tabs">
          <button v-for="tab in tabs" :key="tab.value" :class="{ selected: mode === tab.value }" @click="switchMode(tab.value)">{{ tab.label }}</button>
        </view>
        <button class="ul-secondary refresh-btn" :disabled="loading" @click="load(false)">↻ 刷新</button>
      </view>
      <view class="category-chips">
        <button class="ul-chip" :class="{ 'is-active': competitionId === '' }" @click="selectCompetition('')">全部赛事</button>
        <button v-for="competition in competitions" :key="competition.id" class="ul-chip" :class="{ 'is-active': competitionId === competition.id }" @click="selectCompetition(competition.id)">{{ competition.name }}</button>
      </view>
    </view>
    <view v-if="student" class="match-banner" @click="goMatch">
      <view>
        <text class="banner-title">这些队缺你 ↗</text>
        <text class="banner-copy">完善技能卡后，按目标赛事反向匹配还在缺人的队伍。</text>
      </view>
      <text class="banner-symbol">⟡</text>
    </view>
    <view v-if="loadError" class="ul-panel ul-state">
      <text class="ul-state-symbol">↻</text>
      <text class="ul-state-title">暂时没加载出来</text>
      <button class="ul-secondary" @click="load(false)">重新加载</button>
    </view>
    <view v-else class="team-grid">
      <view v-for="team in teams" :key="team.id" class="ul-panel team-card" @click="open(team.id)">
        <view class="ul-row">
          <text class="ul-tag">{{ team.competitionName }}</text>
          <text class="ul-tag" :class="team.status === 'closed' ? 'ul-tag--gray' : 'ul-tag--green'">{{ statusLabel(team) }}</text>
        </view>
        <text class="team-title">{{ team.name }}</text>
        <text v-if="team.intro" class="team-intro">{{ team.intro }}</text>
        <view class="gap-list">
          <view v-for="gap in team.gaps" :key="gap.id" class="gap-row">
            <view class="gap-info">
              <text class="gap-tag">缺 {{ gap.tagName }}</text>
              <text v-if="gap.note" class="gap-note">{{ gap.note }}</text>
            </view>
            <text class="gap-count">{{ gap.filled }}/{{ gap.count }}</text>
          </view>
        </view>
        <view class="team-footer">
          <text class="ul-muted">已集结 {{ team.memberCount }} 人 · 还缺 {{ team.openSlots }} 位</text>
          <button class="card-link" @click.stop="open(team.id)">查看 <text>↗</text></button>
        </view>
      </view>
    </view>
    <view v-if="!teams.length && !loading && !loadError" class="ul-panel ul-state">
      <text class="ul-state-symbol">{{ mode === 'recruiting' ? '✦' : '◷' }}</text>
      <text class="ul-state-title">{{ mode === 'recruiting' ? '这个赛事还没有队伍' : '这里还没有记录' }}</text>
      <text class="ul-muted">{{ mode === 'recruiting' ? '换一个赛事看看，或自己发起一支队伍。' : '我发起或加入的队伍会出现在这里。' }}</text>
      <button v-if="student && mode === 'recruiting'" class="ul-primary" @click="goCreate">发起一支队伍</button>
    </view>
    <button v-if="teams.length < total && !loadError" class="ul-secondary load-more" :disabled="loading" @click="load(true)">加载更多队伍</button>
    <text v-if="loading" class="loading-text">正在寻找队友…</text>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { listCompetitions, listTeams, statusLabel, type Competition, type Team, type TeamMode } from '@/api/team'
import { ensureCampus } from '../buddy/guard'

const tabs: { value: TeamMode; label: string }[] = [
  { value: 'recruiting', label: '招募中' }, { value: 'joined', label: '我加入的' }, { value: 'mine', label: '我发起的' },
]
const mode = ref<TeamMode>('recruiting')
const competitionId = ref('')
const competitions = ref<Competition[]>([])
const teams = ref<Team[]>([])
const loading = ref(false)
const loadError = ref(false)
const total = ref(0)
const student = ref(false)
let page = 0
let revision = 0

async function load(more = false) {
  const requestRevision = ++revision
  const nextPage = more ? page + 1 : 1
  loading.value = true
  loadError.value = false
  try {
    const result = await listTeams(mode.value, competitionId.value, nextPage)
    if (requestRevision !== revision) return
    teams.value = more ? [...teams.value, ...result.items] : result.items
    total.value = result.total
    page = nextPage
  } catch (error) {
    if (requestRevision === revision) loadError.value = true
    console.error(error)
  } finally {
    if (requestRevision === revision) loading.value = false
  }
}

function switchMode(value: TeamMode) { mode.value = value; load(false) }
function selectCompetition(id: string) { competitionId.value = id; load(false) }
function goCreate() { uni.navigateTo({ url: '/pages/team/create' }) }
function goProfile() { uni.navigateTo({ url: '/pages/team/profile' }) }
function goMatch() { uni.navigateTo({ url: '/pages/team/match' }) }
function open(id: string) { uni.navigateTo({ url: `/pages/team/detail?id=${id}` }) }

onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    student.value = user.identity === 'student'
    if (!competitions.value.length) competitions.value = await listCompetitions()
    await load(false)
  } catch (error) { console.error(error) }
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.header-actions { display: flex; gap: 10px; flex-shrink: 0; }
.header-btn { min-height: 42px; padding: 0 16px; font-size: 12px; }
.list-controls { display: flex; flex-direction: column; gap: 16px; }
.tabs { display: flex; gap: 4px; padding: 5px; border-radius: 13px; background: #eaeef6; }
.tabs button { margin: 0; padding: 0 21px; height: 37px; line-height: 37px; border-radius: 9px; background: transparent; color: #7e889e; font-size: 13px; }
.tabs button::after { border: none; }
.tabs .selected { background: #fff; color: #4b5edb; font-weight: 600; box-shadow: 0 2px 7px rgba(50, 66, 114, .07); }
.refresh-btn { min-height: 39px; padding: 0 15px; font-size: 12px; }
.category-chips { display: flex; flex-wrap: wrap; gap: 9px; }
.match-banner { display: flex; align-items: center; justify-content: space-between; gap: 18px; padding: 22px 26px; border-radius: 18px; background: linear-gradient(115deg, #eef6ff, #e8f0ff 70%, #f0efff); cursor: pointer; }
.banner-title { display: block; color: #3f63b3; font-size: 17px; font-weight: 700; }
.banner-copy { display: block; margin-top: 6px; color: #6d83a8; font-size: 12px; }
.banner-symbol { font-size: 30px; color: #7f9af0; }
.team-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 20px; }
.team-grid:empty { display: none; }
.team-card { cursor: pointer; transition: border-color .2s, box-shadow .2s; }
.team-title { display: block; margin-top: 15px; color: #26324d; font-size: 19px; font-weight: 700; line-height: 1.5; overflow-wrap: anywhere; }
.team-intro { display: block; margin-top: 8px; color: #6d7a92; font-size: 12px; line-height: 1.7; overflow: hidden; text-overflow: ellipsis; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }
.gap-list { display: flex; flex-direction: column; gap: 9px; margin: 18px 0; }
.gap-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 10px 13px; border-radius: 10px; background: #f7f8fc; }
.gap-info { min-width: 0; }
.gap-tag { display: block; color: #5a67c9; font-size: 12px; font-weight: 700; }
.gap-note { display: block; margin-top: 3px; color: #8b96ab; font-size: 10px; overflow-wrap: anywhere; }
.gap-count { flex-shrink: 0; color: #6473db; font-size: 13px; font-weight: 700; }
.team-footer { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding-top: 16px; border-top: 1px solid #f0f2f7; }
.card-link { flex-shrink: 0; display: flex; gap: 8px; align-items: center; padding: 6px 2px 6px 8px; margin: 0; background: transparent; color: #6979df; font-size: 12px; line-height: 1.5; }
.card-link::after { border: none; }
.load-more { align-self: center; }
.loading-text { text-align: center; color: #929db3; font-size: 12px; }
@media (hover: hover) { .team-card:hover { border-color: #c9d1ff; box-shadow: 0 9px 30px rgba(61, 80, 145, .08); } }
@media (max-width: 760px) { .team-grid { grid-template-columns: minmax(0, 1fr); } }
@media (max-width: 600px) { .ul-page-header { flex-direction: column; } .header-actions { align-self: flex-start; } .tabs { flex: 1; } .tabs button { flex: 1; padding: 0 8px; font-size: 12px; } .category-chips { gap: 7px; } .match-banner { padding: 18px 20px; } }
</style>
