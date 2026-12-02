<template>
  <view class="td-page team-page">
    <view class="page-head">
      <view class="page-head-text">
        <view v-if="student" class="page-head-context"><t-icon name="location" size="14px" /><text>{{ schoolName || '校园' }}</text></view>
        <text class="page-head-title">组队</text>
      </view>
      <t-button v-if="student" theme="primary" size="small" icon="add" @click="goCreate">发起组队</t-button>
    </view>
    <template v-if="student">
      <t-tabs :value="matching ? 'matching' : 'recruiting'" :swipeable="false" :space-evenly="true" @change="onModeChange">
        <t-tab-panel value="recruiting" label="招募中" />
        <t-tab-panel value="matching" label="匹配推荐" />
      </t-tabs>
      <view class="filters">
        <view class="filter-row" aria-label="组队类型">
          <t-tag :variant="!category ? 'light' : 'outline'" :theme="!category ? 'primary' : 'default'" @click="selectCategory('')">全部</t-tag>
          <t-tag v-for="item in teamCategories" :key="item.value" :variant="category === item.value ? 'light' : 'outline'" :theme="category === item.value ? 'primary' : 'default'" @click="selectCategory(item.value)">{{ item.label }}</t-tag>
        </view>
      </view>

      <template v-if="matching">
        <view v-if="needProfile" class="td-block">
          <t-empty icon="user-add" description="完善技能卡后查看匹配" />
          <view class="td-actions"><t-button theme="primary" @click="goProfile">编辑技能卡</t-button></view>
        </view>
        <view v-else-if="matchError" class="td-block">
          <t-empty icon="error-circle" description="暂时无法加载匹配推荐" />
          <view class="td-actions"><t-button variant="outline" @click="loadMatching">重试</t-button></view>
        </view>
        <view v-else-if="!matches.length && !matchLoading" class="td-block">
          <t-empty icon="search" :description="category === 'research' ? '暂无与你技能匹配的科研队伍' : category === 'competition' ? '暂无与你技能匹配的竞赛队伍' : '暂无与你技能匹配的岗位'" />
          <view class="td-actions"><t-button variant="outline" @click="goProfile">调整技能卡</t-button></view>
        </view>
        <t-cell-group v-else theme="card" class="group">
          <t-cell v-for="match in matches" :key="match.teamId" :title="match.teamName" :description="`${match.category === 'research' ? '科研' : '竞赛'} · ${match.competitionName}${match.missingTags.length ? ' · 缺 ' + match.missingTags.join('、') : ''}`" arrow hover @click="open(match.teamId)">
            <template #note><t-tag size="small" variant="light" theme="success">匹配 {{ match.matches }} 岗</t-tag></template>
          </t-cell>
        </t-cell-group>
        <view v-if="matchLoading" class="td-loading"><t-loading theme="dots" text="正在匹配岗位" /></view>
      </template>

      <template v-else>
        <view class="filters">
          <view class="filter-row" aria-label="赛事筛选">
            <t-tag :variant="!competitionId ? 'light' : 'outline'" :theme="!competitionId ? 'primary' : 'default'" @click="selectCompetition('')">{{ category === 'research' ? '全部方向' : category === 'competition' ? '全部赛事' : '全部' }}</t-tag>
            <t-tag v-for="competition in primaryCompetitions" :key="competition.id" :variant="competitionId === competition.id ? 'light' : 'outline'" :theme="competitionId === competition.id ? 'primary' : 'default'" @click="selectCompetition(competition.id)">{{ shortCompetition(competition.name) }}</t-tag>
            <picker v-if="competitions.length > primaryCompetitions.length" :range="competitionNames" :value="competitionIndex" @change="selectCompetition(competitions[Number($event.detail.value) - 1]?.id ?? '')">
              <t-tag :variant="hiddenCompetition ? 'light' : 'outline'" :theme="hiddenCompetition ? 'primary' : 'default'" icon="filter">{{ hiddenCompetition ? shortCompetition(hiddenCompetition.name) : '更多' }}</t-tag>
            </picker>
          </view>
          <view class="role-filters">
            <t-search :value="roleQuery" placeholder="搜索岗位或职责" shape="round" class="role-search" @change="onRoleQuery" />
            <picker :range="skillNames" :value="skillIndex" @change="skillIndex = Number($event.detail.value)">
              <t-tag :variant="skillIndex > 0 ? 'light' : 'outline'" :theme="skillIndex > 0 ? 'primary' : 'default'" size="large">{{ skillNames[skillIndex] }}</t-tag>
            </picker>
          </view>
        </view>
        <view v-if="loadError" class="td-block">
          <t-empty icon="error-circle" description="暂时无法加载队伍" />
          <view class="td-actions"><t-button variant="outline" @click="load(false)">重试</t-button></view>
        </view>
        <t-cell-group v-for="group in teamGroups" v-else :key="group.id" theme="card" :title="group.name" class="group">
          <t-cell v-for="{ team, gaps } in group.items" :key="team.id" :title="team.name" :description="teamDescription(team, gaps)" arrow hover @click="open(team.id)">
            <template #note><t-tag size="small" variant="light" :theme="team.openSlots > 1 ? 'success' : 'warning'">剩 {{ team.openSlots }} 位</t-tag></template>
          </t-cell>
        </t-cell-group>
        <view v-if="!teamGroups.length && !loading && !loadError" class="td-block">
          <t-empty icon="usergroup" :description="teams.length < total ? '已加载的队伍中暂无匹配岗位' : '当前筛选下暂无招募'" />
          <view v-if="competitionId || skillIndex || roleQuery" class="td-actions"><t-button variant="outline" @click="resetFilters">查看全部</t-button></view>
        </view>
        <view v-if="teams.length < total && !loadError" class="td-actions"><t-button variant="outline" :loading="loading" @click="load(true)">加载更多队伍</t-button></view>
        <view v-if="loading" class="td-loading"><t-loading theme="dots" /></view>
      </template>
      <CoreProductNav active="team" :student="true" />
    </template>
    <view v-else-if="entryError" class="td-block">
      <t-empty icon="error-circle" description="暂时无法进入组队" />
      <view class="td-actions"><t-button theme="primary" @click="show">重试</t-button></view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import CoreProductNav from '@/components/CoreProductNav.vue'
import { getMyTeamProfile, listCompetitions, listMatchingTeams, listSkillTags, listTeams, teamCategories, type Competition, type SkillTag, type Team, type TeamCategory, type TeamGap, type TeamMatching } from '@/api/team'
import { ensureCampus } from '../buddy/guard'

const student = ref(false)
const schoolName = ref('')
const entryError = ref(false)
const matching = ref(false)
const category = ref<TeamCategory | ''>('')
const competitionId = ref('')
const allCompetitions = ref<Competition[]>([])
const competitions = computed(() => category.value
  ? allCompetitions.value.filter(item => (item.category || 'competition') === category.value)
  : allCompetitions.value)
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
const primaryCompetitions = computed(() => competitions.value.slice(0, 3))
const competitionNames = computed(() => [category.value === 'research' ? '全部方向' : '全部赛事', ...competitions.value.map(item => item.name)])
const competitionIndex = computed(() => competitions.value.findIndex(item => item.id === competitionId.value) + 1)
const hiddenCompetition = computed(() => competitions.value.find((item, index) => index >= primaryCompetitions.value.length && item.id === competitionId.value))
const teamGroups = computed(() => {
  const groups = new Map<string, { id: string; name: string; items: { team: Team; gaps: TeamGap[] }[] }>()
  for (const team of teams.value) {
    const gaps = matchingGaps(team)
    if (!gaps.length) continue
    const group = groups.get(team.competitionId) ?? { id: team.competitionId, name: team.competitionName, items: [] }
    group.items.push({ team, gaps })
    groups.set(team.competitionId, group)
  }
  return [...groups.values()]
})
function shortCompetition(name: string) { return name === '数学建模竞赛' ? '数模' : name === '创新创业训练' ? '创新训练' : name }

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
    const result = await listTeams('recruiting', competitionId.value, nextPage, category.value)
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
    needProfile.value = !profile.skillTags.length
    matches.value = needProfile.value ? [] : await listMatchingTeams(category.value)
  } catch (error) {
    matchError.value = true
    console.error(error)
  } finally { matchLoading.value = false }
}

function onModeChange(context: { value: string | number }) { selectMatching(context.value === 'matching') }
function onRoleQuery(context: { value: string }) { roleQuery.value = context.value }
function teamDescription(team: Team, gaps: TeamGap[]) {
  const effort = team.weeklyHours == null ? '投入待商议' : '每周 ' + team.weeklyHours + ' 小时'
  const duration = team.durationWeeks != null ? ' · ' + team.durationWeeks + ' 周' : ''
  const deadline = team.recruitDeadline ? ' · ' + team.recruitDeadline.slice(5, 10).replace('-', '/') + ' 截止' : ''
  const roles = gaps.slice(0, 3).map(gap => gap.tagName + ' ' + gapRemaining(gap)).join('、')
  return effort + duration + deadline + (roles ? ' · 缺 ' + roles + (gaps.length > 3 ? ' 等' : '') : '')
}
function selectMatching(value: boolean) {
  if (matching.value === value) return
  matching.value = value
  if (value) void loadMatching()
  else if (!page) void load(false)
}

function selectCategory(value: TeamCategory | '') {
  if (category.value === value) return
  category.value = value
  competitionId.value = ''
  if (matching.value) void loadMatching()
  else void load(false)
}
function selectCompetition(id: string) {
  if (competitionId.value === id) return
  competitionId.value = id
  void load(false)
}
function resetFilters() {
  roleQuery.value = ''
  skillIndex.value = 0
  selectCompetition('')
}
function goCreate() { uni.navigateTo({ url: '/pages/team/create' + (category.value === 'research' ? '?category=research' : '') }) }
function goProfile() { uni.navigateTo({ url: '/pages/team/profile' }) }
function open(id: string) { uni.navigateTo({ url: '/pages/team/detail?id=' + id }) }

async function show() {
  entryError.value = false
  try {
    const user = await ensureCampus()
    if (!user) return
    if (legacyScope) { uni.redirectTo({ url: '/pages/activity/list?tab=teams&scope=' + legacyScope }); return }
    student.value = true
    schoolName.value = user.schoolName || ''
    if (!allCompetitions.value.length) void listCompetitions().then(items => { allCompetitions.value = items }).catch(error => console.error(error))
    if (!skillTags.value.length) void listSkillTags().then(items => { skillTags.value = items }).catch(error => console.error(error))
    if (matching.value) await loadMatching()
    else await load(false)
  } catch (error) { entryError.value = true; console.error(error) }
}

onLoad(options => {
  matching.value = options?.view === 'matching'
  if (options?.category === 'research' || options?.category === 'competition') category.value = options.category
  if (options?.mode === 'mine' || options?.mode === 'joined') legacyScope = options.mode === 'mine' ? 'hosted' : 'joined'
})
onShow(show)
</script>

<style scoped>
.team-page { padding-bottom: 0; }
.group { display: block; margin-top: 12px; }
.filters { display: flex; flex-direction: column; gap: 8px; padding: 12px 16px 0; }
.filter-row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.role-filters { display: flex; align-items: center; gap: 8px; }
.role-search { flex: 1; min-width: 0; }
</style>
