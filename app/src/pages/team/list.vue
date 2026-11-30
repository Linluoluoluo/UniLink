<template>
  <view class="page ul-page recruitment-page recruitment-blackberry">
    <view class="recruitment-heading">
      <view class="recruitment-label">
        <view v-if="student" class="recruitment-context">
          <RecruitmentIcon name="place" /> <text>{{ schoolName || '校园' }}</text>
        </view>
        <text class="ul-title">组队</text>
      </view>
      <button v-if="student" class="ul-primary recruitment-action" @click="goCreate"><RecruitmentIcon name="plus" />发起组队</button>
    </view>
    <template v-if="student">
      <view class="recruitment-switch" aria-label="找队伍方式">
        <button :aria-pressed="!matching" @click="selectMatching(false)">招募中</button>
        <button :aria-pressed="matching" @click="selectMatching(true)"><RecruitmentIcon name="sparkle" />匹配推荐</button>
      </view>
      <view class="recruitment-filter-row category-row" aria-label="组队类型">
        <button class="recruitment-filter" :aria-pressed="!category" @click="selectCategory('')">全部</button>
        <button v-for="item in teamCategories" :key="item.value" class="recruitment-filter" :aria-pressed="category === item.value" @click="selectCategory(item.value)">{{ item.label }}</button>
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
          <text class="ul-state-title">{{ category === 'research' ? '暂无与你技能匹配的科研队伍' : category === 'competition' ? '暂无与你技能匹配的竞赛队伍' : '暂无与你技能匹配的岗位' }}</text>
          <button class="ul-secondary" @click="goProfile">调整技能卡</button>
        </view>
        <view v-else class="recruitment-feed">
          <button v-for="match in matches" :key="match.teamId" class="recruitment-card" @click="open(match.teamId)">
            <view class="recruitment-mark"><RecruitmentIcon name="sparkle" /></view>
            <view class="recruitment-card-body">
              <view class="recruitment-card-top"><text class="recruitment-card-title">{{ match.teamName }}</text><text class="recruitment-cue">匹配 {{ match.matches }} 岗</text></view>
              <view class="recruitment-card-meta"><text>{{ match.category === 'research' ? '科研' : '竞赛' }} · {{ match.competitionName }}</text></view>
            </view>
            <view class="recruitment-card-foot">
              <view class="team-roles"><text v-for="tag in match.missingTags" :key="tag" class="team-skill">{{ tag }}</text></view>
              <view class="recruitment-card-link">看岗位 <RecruitmentIcon name="next" /></view>
            </view>
          </button>
        </view>
        <text v-if="matchLoading" class="recruitment-note" role="status">正在匹配岗位…</text>
      </template>
      <template v-else>
        <view class="recruitment-filters">
          <view class="recruitment-filter-row is-types" aria-label="赛事筛选">
            <button class="recruitment-filter" :aria-pressed="!competitionId" @click="selectCompetition('')">{{ category === 'research' ? '全部方向' : category === 'competition' ? '全部赛事' : '全部' }}</button>
            <button v-for="competition in primaryCompetitions" :key="competition.id" class="recruitment-filter" :aria-pressed="competitionId === competition.id" @click="selectCompetition(competition.id)">{{ shortCompetition(competition.name) }}</button>
            <picker v-if="competitions.length > primaryCompetitions.length" :range="competitionNames" :value="competitionIndex" @change="selectCompetition(competitions[Number($event.detail.value) - 1]?.id ?? '')">
              <view class="recruitment-filter team-more" :aria-pressed="!!hiddenCompetition"><RecruitmentIcon name="filters" /> <text>{{ hiddenCompetition ? shortCompetition(hiddenCompetition.name) : '更多' }}</text></view>
            </picker>
          </view>
          <view class="role-filters">
            <view class="role-search">
              <RecruitmentIcon name="search" />
              <input v-model="roleQuery" aria-label="搜索岗位" placeholder="搜索岗位或职责">
            </view>
            <picker class="skill-picker" :range="skillNames" :value="skillIndex" @change="skillIndex = Number($event.detail.value)">
              <view class="recruitment-filter" :aria-pressed="skillIndex > 0"><text>{{ skillNames[skillIndex] }}</text><RecruitmentIcon name="down" /></view>
            </picker>
          </view>
        </view>
        <view v-if="loadError" class="ul-panel ul-state">
          <text class="ul-state-title">暂时无法加载队伍</text>
          <button class="ul-secondary" @click="load(false)">重试</button>
        </view>
        <view v-else class="recruitment-groups">
          <view v-for="group in teamGroups" :key="group.id" class="recruitment-group">
            <view class="recruitment-group-label"><text>{{ group.name }}</text><view class="recruitment-group-rule" aria-hidden="true" /></view>
            <view class="recruitment-feed">
              <button v-for="{ team, gaps } in group.items" :key="team.id" class="recruitment-card" @click="open(team.id)">
                <view class="recruitment-mark" :class="{ 'is-neutral': team.openSlots > 1 }"><RecruitmentIcon name="team" /></view>
                <view class="recruitment-card-body">
                  <view class="recruitment-card-top">
                    <text class="recruitment-card-title">{{ team.name }}</text>
                    <text class="recruitment-cue" :class="{ 'is-open': team.openSlots > 1 }">剩 {{ team.openSlots }} 位</text>
                  </view>
                  <view class="recruitment-card-meta">
                    <view class="recruitment-meta-item"><RecruitmentIcon name="clock" /><text>{{ team.weeklyHours == null ? '投入待商议' : '每周 ' + team.weeklyHours + ' 小时' }}<template v-if="team.durationWeeks != null"> · {{ team.durationWeeks }} 周</template></text></view>
                    <view v-if="team.recruitDeadline" class="recruitment-meta-item"><RecruitmentIcon name="calendar" /><text>{{ team.recruitDeadline.slice(5, 10).replace('-', '/') }} 截止</text></view>
                  </view>
                </view>
                <view class="recruitment-card-foot">
                  <view class="team-roles">
                    <text v-for="gap in gaps.slice(0, 3)" :key="gap.id" class="team-skill">{{ gap.tagName }} · {{ gapRemaining(gap) }}</text>
                    <text v-if="gaps.length > 3" class="team-skill">+{{ gaps.length - 3 }}</text>
                  </view>
                  <view class="recruitment-card-link">看岗位 <RecruitmentIcon name="next" /></view>
                </view>
              </button>
            </view>
          </view>
        </view>
        <view v-if="!teamGroups.length && !loading && !loadError" class="ul-panel ul-state">
          <text class="ul-state-title">{{ teams.length < total ? '已加载的队伍中暂无匹配岗位' : '当前筛选下暂无招募' }}</text>
          <button v-if="competitionId || skillIndex || roleQuery" class="ul-secondary" @click="resetFilters">查看全部</button>
        </view>
        <button v-if="teams.length < total && !loadError" class="ul-secondary" :disabled="loading" @click="load(true)">加载更多队伍</button>
        <text v-if="loading" class="recruitment-note" role="status">正在加载队伍…</text>
      </template>
      <CoreProductNav active="team" :student="true" recruitment />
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
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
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

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped src="../../components/recruitment-list.css"></style>
<style scoped>
.role-filters { display: flex; align-items: center; gap: 7px; }
.role-search { display: flex; align-items: center; flex: 1; min-width: 0; gap: 6px; height: 39px; padding: 0 11px; border: 1px solid var(--recruit-line); border-radius: 12px; color: var(--recruit-muted); background: var(--recruit-surface); }
.role-search:focus-within { border-color: var(--recruit-accent); }
.role-search input { flex: 1; min-width: 0; height: 100%; color: var(--recruit-ink); font-size: 12px; }
.skill-picker { flex-shrink: 0; }
.skill-picker .recruitment-filter { min-height: 39px; }
.skill-picker text, .team-more text { max-width: 76px; overflow: hidden; text-overflow: ellipsis; }
.is-types button.recruitment-filter { max-width: 94px; overflow: hidden; text-overflow: ellipsis; }
.team-roles { display: flex; flex-wrap: wrap; gap: 4px; min-width: 0; }
.team-skill { padding: 2px 5px; border-radius: 6px; background: var(--recruit-inactive); color: var(--recruit-muted); font-size: 11px; overflow-wrap: anywhere; }
</style>
