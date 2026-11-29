<template>
  <view class="page ul-page recruitment-page team-page">
    <view class="recruitment-heading">
      <text class="ul-title">科研竞赛组队</text>
      <view v-if="student" class="recruitment-actions">
        <button class="ul-primary recruitment-action" @click="goCreate">＋ 发起组队</button>
      </view>
    </view>
    <template v-if="student">
      <view class="recruitment-switch" aria-label="找队伍方式">
        <button :aria-pressed="!matching" @click="selectMatching(false)">招募中</button>
        <button :aria-pressed="matching" @click="selectMatching(true)">匹配推荐</button>
      </view>
      <template v-if="matching">
        <view v-if="needProfile" class="ul-panel ul-state">
          <text class="ul-state-title">完善技能卡后查看匹配</text>
          <button class="ul-primary recruitment-action" @click="goProfile">编辑技能卡</button>
        </view>
        <view v-else-if="matchError" class="ul-panel ul-state">
          <text class="ul-state-title">暂时无法加载匹配推荐</text>
          <button class="ul-secondary" @click="loadMatching">重试</button>
        </view>
        <view v-else-if="!matches.length && !matchLoading" class="ul-panel ul-state">
          <text class="ul-state-title">目标赛事下暂无匹配岗位</text>
          <button class="ul-secondary" @click="goProfile">调整技能卡</button>
        </view>
        <view v-else class="recruitment-feed">
          <button v-for="match in matches" :key="match.teamId" class="recruitment-card" @click="open(match.teamId)">
            <view class="team-card-top"><text>{{ match.competitionName }}</text><text class="recruitment-cue">匹配 {{ match.matches }} 个岗位</text></view>
            <text class="recruitment-card-title">{{ match.teamName }}</text>
            <view class="recruitment-card-meta"><text v-for="tag in match.missingTags" :key="tag" class="team-skill">{{ tag }}</text></view>
          </button>
        </view>
        <text v-if="matchLoading" class="recruitment-note" role="status">正在匹配岗位…</text>
      </template>
      <template v-else>
        <view class="recruitment-filters">
          <view class="recruitment-filter-row" aria-label="赛事筛选">
            <button class="recruitment-filter" :aria-pressed="!competitionId" @click="selectCompetition('')">全部赛事</button>
            <button v-for="competition in competitions" :key="competition.id" class="recruitment-filter" :aria-pressed="competitionId === competition.id" @click="selectCompetition(competition.id)">{{ competition.name }}</button>
          </view>
          <view class="role-filters">
            <input v-model="roleQuery" class="ul-input" aria-label="搜索岗位" placeholder="搜索岗位或职责">
            <picker class="skill-picker" :range="skillNames" :value="skillIndex" @change="skillIndex = Number($event.detail.value)">
              <view class="recruitment-filter" :aria-pressed="skillIndex > 0">{{ skillNames[skillIndex] }} ⌄</view>
            </picker>
          </view>
        </view>
        <view v-if="loadError" class="ul-panel ul-state">
          <text class="ul-state-title">暂时无法加载队伍</text>
          <button class="ul-secondary" @click="load(false)">重试</button>
        </view>
        <view v-else class="recruitment-feed">
          <button v-for="team in visibleTeams" :key="team.id" class="recruitment-card" @click="open(team.id)">
            <view class="team-card-top"><text>{{ team.competitionName }}</text><text class="recruitment-cue">剩 {{ team.openSlots }} 个名额</text></view>
            <text class="recruitment-card-title">{{ team.name }}</text>
            <view class="recruitment-card-meta">
              <text>{{ team.weeklyHours == null ? '每周投入待商议' : '每周 ' + team.weeklyHours + ' 小时' }}</text>
              <text v-if="team.durationWeeks != null">持续 {{ team.durationWeeks }} 周</text>
            </view>
            <view class="team-roles">
              <text v-for="gap in matchingGaps(team).slice(0, 3)" :key="gap.id" class="team-skill">{{ gap.tagName }} · {{ gapRemaining(gap) }} 位</text>
              <text v-if="matchingGaps(team).length > 3" class="ul-muted">另有 {{ matchingGaps(team).length - 3 }} 个岗位</text>
              <text class="recruitment-arrow" aria-hidden="true">›</text>
            </view>
          </button>
        </view>
        <view v-if="!visibleTeams.length && !loading && !loadError" class="ul-panel ul-state">
          <text class="ul-state-title">{{ teams.length < total ? '已加载的队伍中暂无匹配岗位' : '当前筛选下暂无招募' }}</text>
        </view>
        <button v-if="teams.length < total && !loadError" class="ul-secondary" :disabled="loading" @click="load(true)">加载更多队伍</button>
        <text v-if="loading" class="recruitment-note" role="status">正在加载队伍…</text>
      </template>
      <CoreProductNav active="team" :student="true" />
    </template>
    <view v-else-if="entryError" class="ul-panel ul-state">
      <text class="ul-state-title">暂时无法进入组队</text>
      <button class="ul-secondary" @click="show">重试</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import CoreProductNav from '@/components/CoreProductNav.vue'
import { getMyTeamProfile, listCompetitions, listMatchingTeams, listSkillTags, listTeams, type Competition, type SkillTag, type Team, type TeamGap, type TeamMatching } from '@/api/team'
import { ensureCampus } from '../buddy/guard'

const student = ref(false)
const entryError = ref(false)
const matching = ref(false)
const competitionId = ref('')
const competitions = ref<Competition[]>([])
const skillTags = ref<SkillTag[]>([])
const skillIndex = ref(0)
const roleQuery = ref('')
const teams = ref<Team[]>([])
const loading = ref(false)
const loadError = ref(false)
const total = ref(0)
const matches = ref<TeamMatching[]>([])
const matchLoading = ref(false)
const matchError = ref(false)
const needProfile = ref(false)
let page = 0
let revision = 0
let legacyScope = ''

const skillNames = computed(() => ['全部技能', ...skillTags.value.map(tag => tag.name)])
const skillId = computed(() => skillTags.value[skillIndex.value - 1]?.id)
const visibleTeams = computed(() => teams.value.filter(team => matchingGaps(team).length > 0))

function gapRemaining(gap: TeamGap) { return Math.max(gap.count - gap.filled - gap.reserved, 0) }
function matchingGaps(team: Team) {
  const query = roleQuery.value.trim().toLowerCase()
  return team.gaps.filter(gap => gapRemaining(gap) > 0
    && (!skillId.value || skillId.value === gap.skillTagId)
    && (!query || (gap.tagName + ' ' + (gap.note ?? '')).toLowerCase().includes(query)))
}

async function load(more = false) {
  const requestRevision = ++revision
  const nextPage = more ? page + 1 : 1
  loading.value = true
  loadError.value = false
  try {
    const result = await listTeams('recruiting', competitionId.value, nextPage)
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

async function loadMatching() {
  if (matchLoading.value) return
  matchLoading.value = true
  matchError.value = false
  needProfile.value = false
  try {
    const profile = await getMyTeamProfile()
    needProfile.value = !profile.targetEvent || !profile.skillTags.length
    matches.value = needProfile.value ? [] : await listMatchingTeams()
  } catch (error) {
    matchError.value = true
    console.error(error)
  } finally { matchLoading.value = false }
}

function selectMatching(value: boolean) {
  if (matching.value === value) return
  matching.value = value
  if (value) void loadMatching()
  else if (!page) void load(false)
}

function selectCompetition(id: string) {
  if (competitionId.value === id) return
  competitionId.value = id
  void load(false)
}
function goCreate() { uni.navigateTo({ url: '/pages/team/create' }) }
function goProfile() { uni.navigateTo({ url: '/pages/team/profile' }) }
function open(id: string) { uni.navigateTo({ url: '/pages/team/detail?id=' + id }) }

async function show() {
  entryError.value = false
  try {
    const user = await ensureCampus()
    if (!user) return
    if (user.identity === 'alumni') { uni.redirectTo({ url: '/pages/reunion/list' }); return }
    if (legacyScope) { uni.redirectTo({ url: '/pages/activity/list?tab=teams&scope=' + legacyScope }); return }
    student.value = true
    if (!competitions.value.length) void listCompetitions().then(items => { competitions.value = items }).catch(error => console.error(error))
    if (!skillTags.value.length) void listSkillTags().then(items => { skillTags.value = items }).catch(error => console.error(error))
    if (matching.value) await loadMatching()
    else await load(false)
  } catch (error) { entryError.value = true; console.error(error) }
}

onLoad(options => {
  matching.value = options?.view === 'matching'
  if (options?.mode === 'mine' || options?.mode === 'joined') legacyScope = options.mode === 'mine' ? 'hosted' : 'joined'
})
onShow(show)
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped src="../../components/recruitment-list.css"></style>
<style scoped>
.team-page { --recruit-accent: #966016; --recruit-strong: #75460e; --recruit-shadow: #95622329; --recruit-soft: #fff0cf; --recruit-line: #e9d4a2; }
.role-filters { display: flex; align-items: center; gap: 8px; }
.role-filters .ul-input { flex: 1; min-width: 0; min-height: 40px; height: 40px; }
.skill-picker { flex-shrink: 0; }
.role-filters .recruitment-filter { max-width: 128px; overflow: hidden; text-overflow: ellipsis; }
.team-card-top { display: flex; justify-content: space-between; align-items: center; gap: 8px; margin-bottom: 6px; color: #6b604e; font-size: 12px; }
.team-card-top .recruitment-cue { flex-shrink: 0; }
.team-roles { display: flex; align-items: center; flex-wrap: wrap; gap: 5px; margin-top: 10px; }
.team-skill { padding: 3px 7px; border-radius: 7px; color: #75521c; background: #f9f2e2; font-size: 11px; }
.team-roles .recruitment-arrow { margin-left: auto; }
</style>
