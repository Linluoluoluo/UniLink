<template>
  <view class="td-page buddy-page">
    <view class="page-head">
      <view class="page-head-text">
        <view v-if="student" class="page-head-context"><t-icon name="location" size="14px" /><text>{{ schoolName || '校园' }}</text></view>
        <text class="page-head-title">找同伴</text>
      </view>
      <t-button v-if="student" theme="primary" size="small" icon="add" @click="publish">发起邀约</t-button>
    </view>
    <template v-if="student">
      <t-tabs :value="matchingOpen ? 'matching' : 'posts'" :swipeable="false" :space-evenly="true" @change="onModeChange">
        <t-tab-panel value="posts" label="招募中" />
        <t-tab-panel value="matching" label="智能成局" />
      </t-tabs>

      <template v-if="matchingOpen">
        <t-cell-group theme="card" :title="`我的意向 · ${myIntents.length + myMatchingPosts.length} 条有效`" class="group">
          <t-cell v-if="!myIntents.length && !myMatchingPosts.length" title="还没有意向" description="发布你想做的事，系统会同时匹配其他意向和帖子。" />
          <t-cell v-for="intent in myIntents" :key="intent.id" :title="intent.activityProject" :description="intentSummary(intent)">
            <template #note>
              <view class="intent-note">
                <t-tag v-if="intent.status === 'committed'" size="small" variant="light" :theme="intentFormed(intent) ? 'success' : 'primary'">{{ intentFormed(intent) ? '已成局' : '已选组' }}</t-tag>
                <t-button v-if="!intentFormed(intent)" size="extra-small" variant="text" theme="danger" @click="removeIntent(intent)">撤销</t-button>
              </view>
            </template>
          </t-cell>
          <t-cell v-for="post in myMatchingPosts" :key="post.id" :title="post.title" :description="`${post.activityProject ?? '帖子'} · ${beijingTime(post.activityTime)} · 已有 ${post.joinedCount}/${post.capacity} 人`" arrow hover @click="open(post.id)">
            <template #note><t-tag size="small" variant="light" theme="warning">智能招募帖</t-tag></template>
          </t-cell>
        </t-cell-group>
        <view class="td-actions">
          <t-button variant="outline" icon="refresh" :loading="matchingLoading" @click="loadMatching">刷新候选</t-button>
          <t-button theme="primary" icon="add" @click="openIntentForm">发布意向</t-button>
        </view>

        <text class="td-section-title">候选组 · 可同时进入多个候选组</text>
        <view v-for="group in candidateGroups" :key="group.id" class="td-card candidate">
          <view class="td-row">
            <text class="td-subtitle">{{ group.activityProject }}</text>
            <view class="td-spacer" />
            <t-tag size="small" variant="light" :theme="group.status === 'selected' ? 'success' : group.myDecision === 'accepted' ? 'primary' : 'default'">{{ group.status === 'selected' ? '已成局' : group.myDecision === 'accepted' ? '已选择' : '待选择' }}</t-tag>
          </view>
          <text class="td-muted">建议 {{ beijingTime(group.suggestedStart) }} · 匹配 {{ Math.round(group.score * 100) }}%</text>
          <view class="candidate-members">
            <view v-for="member in group.members" :key="`${member.entityType}-${member.entityId}`" class="candidate-member" @click="openCandidateChat(member.userId)">
              <UserAvatar :user-id="member.userId" :nickname="member.nickname" :size="32" />
              <view class="candidate-member-text">
                <text>{{ member.nickname }}</text>
                <text class="td-muted">{{ member.entityType === 'post' ? '帖子' : '意向' }} · {{ member.keywords.slice(0, 2).join('、') }}{{ member.accepted ? ' · 已选择' : '' }}</text>
              </view>
            </view>
          </view>
          <view v-if="group.status === 'active' && group.myDecision !== 'accepted'" class="candidate-actions">
            <t-button size="small" variant="outline" :disabled="matchingLoading" @click="decideGroup(group, 'reject')">暂不合适</t-button>
            <t-button size="small" theme="primary" :disabled="matchingLoading" @click="decideGroup(group, 'accept')">选择这个组</t-button>
          </view>
          <text v-else-if="group.status === 'selected'" class="td-muted">成员均已确认，点击成员即可私聊沟通细节。</text>
        </view>
        <t-empty v-if="!candidateGroups.length" icon="usergroup" :description="activeIntents.length || myMatchingPosts.length ? '暂时还没有同项目、时间重叠的同学。系统每分钟自动重新匹配，有人发布相近意向或智能招募帖时，候选组会出现在这里。' : '发布意向后，系统会把同项目、时间重叠的同学和智能招募帖组成候选组。'" />
        <t-cell-group v-else-if="unmatchedIntents.length" theme="card" title="这些意向暂时还没有候选组" class="group">
          <t-cell v-for="intent in unmatchedIntents" :key="intent.id" :title="intent.activityProject" :description="`${beijingTime(intent.timeWindows[0].start)} · 还没有同项目、时间相近的同学，系统每分钟自动重新匹配`" />
        </t-cell-group>
        <t-cell-group v-if="relatedPosts.length" theme="card" title="同项目正在招募，可直接加入" class="group">
          <t-cell v-for="item in relatedPosts" :key="item.id" :title="item.title" :description="`${beijingTime(item.activityTime)} · ${item.locationText}`" :note="remainingLabel(item)" arrow hover @click="open(item.id)" />
        </t-cell-group>
      </template>

      <template v-else>
        <view class="filters">
          <view class="filter-row" aria-label="活动日期筛选">
            <t-tag v-for="scope in dateScopes" :key="scope.value" :variant="dateScope === scope.value ? 'light' : 'outline'" :theme="dateScope === scope.value ? 'primary' : 'default'" @click="dateScope = scope.value">{{ scope.label }}</t-tag>
          </view>
          <view class="filter-row" aria-label="活动类型筛选">
            <t-tag v-for="category in primaryCategories" :key="category.value" :variant="selectedCategory.value === category.value ? 'light' : 'outline'" :theme="selectedCategory.value === category.value ? 'primary' : 'default'" @click="selectCategory(filters.indexOf(category))">{{ filterLabel(category.value, category.label) }}</t-tag>
            <picker :range="filterNames" :value="categoryIndex" @change="selectCategory(Number($event.detail.value))">
              <t-tag :variant="moreSelected ? 'light' : 'outline'" :theme="moreSelected ? 'primary' : 'default'" icon="filter">{{ moreSelected ? selectedCategory.label : '更多' }}</t-tag>
            </picker>
          </view>
        </view>

        <view v-if="loadError" class="td-block">
          <t-empty icon="error-circle" description="暂时无法加载同伴邀约" />
          <view class="td-actions"><t-button variant="outline" @click="load(false)">重试</t-button></view>
        </view>
        <t-cell-group v-for="group in postGroups" v-else :key="group.date" theme="card" :title="`${dayLabel(group.date)} · ${eventMonthDay(group.date)}`" class="group">
          <t-cell v-for="post in group.posts" :key="post.id" :title="post.title" arrow hover @click="open(post.id)">
            <template #description>
              <view class="post-desc">
                <text>{{ eventTime(post.activityTime) }} · {{ post.locationText }}</text>
                <view class="seats">
                  <view v-if="post.capacity <= 6" class="seat-dots" aria-hidden="true">
                    <view v-for="seat in post.capacity" :key="seat" class="seat" :class="{ 'is-filled': seat <= post.joinedCount }" />
                  </view>
                  <text>{{ post.joinedCount }}/{{ post.capacity }} 人</text>
                </view>
              </view>
            </template>
            <template #left-icon>
              <view class="post-icon"><RecruitmentIcon :name="activityIcon(post.category)" /></view>
            </template>
            <template #note>
              <t-tag size="small" variant="light" :theme="!remaining(post) ? 'default' : remaining(post) > 1 ? 'success' : 'warning'">{{ remainingLabel(post) }}</t-tag>
            </template>
          </t-cell>
        </t-cell-group>
        <view v-if="!postGroups.length && !loading && !loadError" class="td-block">
          <t-empty icon="calendar" :description="posts.length < total ? '已加载的活动中暂无符合条件的同伴邀约' : '当前筛选下暂无同伴邀约'" />
          <view v-if="dateScope !== 'all' || categoryIndex" class="td-actions"><t-button variant="outline" @click="resetFilters">查看全部</t-button></view>
        </view>
        <view v-if="posts.length < total && !loadError" class="td-actions"><t-button variant="outline" :loading="loading" @click="load(true)">加载更多邀约</t-button></view>
        <view v-if="loading" class="td-loading"><t-loading theme="dots" /></view>
      </template>
      <CoreProductNav active="buddy" :student="true" />
    </template>
    <view v-else-if="entryError" class="td-block">
      <t-empty icon="error-circle" description="暂时无法进入找同伴" />
      <view class="td-actions"><t-button theme="primary" @click="show">重试</t-button></view>
    </view>
  </view>
</template>

<script setup lang="ts">
import CoreProductNav from '@/components/CoreProductNav.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { cancelIntent, categories, decideCandidateGroup, listCandidateGroups, listIntents, beijingTime, listBuddies, type BuddyPost, type BuddyIntent, type CandidateGroup } from '@/api/buddy'
import { ensureCampus } from './guard'

const filters = [{ value: '', label: '全部', icon: '' }, ...categories]
const primaryCategoryOrder = ['', 'sport', 'meal', 'study']
const primaryCategories = filters.filter(category => primaryCategoryOrder.includes(category.value))
  .sort((a, b) => primaryCategoryOrder.indexOf(a.value) - primaryCategoryOrder.indexOf(b.value))
const filterNames = filters.map(category => filterLabel(category.value, category.label))
const activityIcons = { sport: 'sport', meal: 'meal', study: 'study', carpool: 'travel', leisure: 'leisure', campus: 'campus' } as const
function activityIcon(value: string) { return activityIcons[value as keyof typeof activityIcons] ?? 'people' }
function filterLabel(value: string, label: string) { return value === 'study' ? '自习' : label }
type DateScope = 'all' | 'today' | 'tomorrow' | 'weekend'
const dateScopes: { value: DateScope; label: string }[] = [
  { value: 'all', label: '全部时间' }, { value: 'today', label: '今天' }, { value: 'tomorrow', label: '明天' }, { value: 'weekend', label: '本周末' },
]
const dateScope = ref<DateScope>('all')
const categoryIndex = ref(0)
const selectedCategory = computed(() => filters[categoryIndex.value])
const moreSelected = computed(() => !primaryCategories.includes(selectedCategory.value))
const student = ref(false)
const schoolName = ref('')
const entryError = ref(false)
const meId = ref('')
const posts = ref<BuddyPost[]>([])
const intents = ref<BuddyIntent[]>([])
const candidateGroups = ref<CandidateGroup[]>([])
const relatedPosts = ref<BuddyPost[]>([])
const myPosts = ref<BuddyPost[]>([])
const matchingLoading = ref(false)
const matchingOpen = ref(false)
const activeIntents = computed(() => intents.value.filter(intent => intent.status === 'active'))
/** 已选组但还在等其他人确认的意向也算有效：要能看到它对应哪个候选组，并且成局前可以撤销。 */
const myIntents = computed(() => intents.value.filter(intent => intent.status === 'active' || intent.status === 'committed'))
/** 还没进任何候选组的有效意向：即使别的意向已有候选组，也要单独提示并给出同项目的招募帖。 */
/** 自己发的、开了智能招募的帖子也参与成局：列进「我的意向」，否则候选组里的「帖子」看起来没有来源。已进候选组的帖子即使选组后关了智能招募也继续显示。 */
const myMatchingPosts = computed(() => myPosts.value.filter(post =>
  candidateGroups.value.some(group => group.members.some(member => member.entityType === 'post' && member.entityId === post.id))
  || (post.smartRecruitment && post.status === 'recruiting' && !post.hidden && post.joinedCount < post.capacity
    && new Date(`${post.matchingDeadline ?? post.activityTime}+08:00`).getTime() > clockNow.value)))
const unmatchedIntents = computed(() => activeIntents.value.filter(intent => !candidateGroups.value.some(group =>
  group.members.some(member => member.entityType === 'intent' && member.entityId === intent.id))))
const loading = ref(false)
const loadError = ref(false)
const total = ref(0)
const clockNow = ref(Date.now())
const postGroups = computed(() => {
  const groups = new Map<string, BuddyPost[]>()
  for (const post of posts.value) {
    if (new Date(post.activityTime + '+08:00').getTime() <= clockNow.value || !matchesDateScope(post.activityTime)) continue
    const date = post.activityTime.slice(0, 10)
    const group = groups.get(date) ?? []
    group.push(post)
    groups.set(date, group)
  }
  return [...groups.entries()].sort(([a], [b]) => a.localeCompare(b)).map(([date, posts]) => ({ date, posts }))
})
onLoad(options => {
  if (options?.mode === 'participating' || options?.mode === 'mine') {
    legacyScope = options.mode === 'mine' ? 'hosted' : 'joined'
  }
  if (options?.matching === '1') matchingOpen.value = true
})
let legacyScope = ''
let visible = false
let page = 0
let revision = 0
let timer: ReturnType<typeof setInterval> | undefined
let pulse: ReturnType<typeof setInterval> | undefined
async function load(more = false) {
  const requestRevision = ++revision
  const nextPage = more ? page + 1 : 1
  loading.value = true
  loadError.value = false
  try {
    const result = await listBuddies('active', selectedCategory.value.value, nextPage)
    if (requestRevision !== revision) return
    posts.value = more ? [...posts.value, ...result.items] : result.items
    total.value = result.total; page = nextPage
  } catch (error) { if (requestRevision === revision) loadError.value = true; console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
function openIntentForm() { uni.navigateTo({ url: '/pages/buddy/intent' }) }
async function loadMatching() {
  if (!student.value || matchingLoading.value) return
  matchingLoading.value = true
  try {
    [intents.value, candidateGroups.value, myPosts.value] = await Promise.all([
      listIntents(), listCandidateGroups(), listBuddies('mine', '', 1).then(result => result.items),
    ])
    await loadRelatedPosts()
  }
  catch (error) { console.error(error) }
  finally { matchingLoading.value = false }
}
/** 有意向还没进候选组时，按这些意向的活动项目找正在招募、还能加入的普通邀约，给用户一个可直接行动的出口。 */
async function loadRelatedPosts() {
  relatedPosts.value = []
  if (!unmatchedIntents.value.length) return
  const projects = new Set(unmatchedIntents.value.map(intent => intent.activityProject))
  const categoryValues = [...new Set(unmatchedIntents.value.map(intent => intent.activityCategory))]
  const pages = await Promise.all(categoryValues.map(category => listBuddies('active', category, 1)))
  const now = Date.now()
  relatedPosts.value = pages.flatMap(result => result.items)
    .filter(item => item.activityProject !== null && projects.has(item.activityProject) && !item.organizer && !item.joined
      && item.joinedCount < item.capacity && new Date(`${item.activityTime}+08:00`).getTime() > now)
    .sort((a, b) => a.activityTime.localeCompare(b.activityTime))
    .slice(0, 3)
}
function intentSummary(intent: BuddyIntent) {
  return `${beijingTime(intent.timeWindows[0].start)} · ${intent.minimumPeople}–${intent.maximumPeople} 人 · ${intent.keywords.join('、')}`
}
function intentFormed(intent: BuddyIntent) {
  return intent.status === 'committed' && candidateGroups.value.some(group => group.id === intent.committedGroupId && group.status === 'selected')
}
function removeIntent(intent: BuddyIntent) {
  const content = intent.status === 'committed' ? '撤销后会退出已选择的候选组。' : '撤销后会同步从相关候选组中移除。'
  uni.showModal({ title: '撤销意向', content, success: async result => {
    if (!result.confirm) return
    try { await cancelIntent(intent.id); await loadMatching() } catch (error) { console.error(error) }
  } })
}
async function decideGroup(group: CandidateGroup, decision: 'accept' | 'reject') {
  if (matchingLoading.value) return
  matchingLoading.value = true
  try {
    await decideCandidateGroup(group.id, decision, group.version)
    intents.value = await listIntents(); candidateGroups.value = await listCandidateGroups()
    await loadRelatedPosts()
    uni.showToast({ title: decision === 'accept' ? '已优先选择该组' : '已移除该候选组', icon: 'none' })
  } catch (error) { console.error(error) }
  finally { matchingLoading.value = false }
}
function openCandidateChat(userId: string) {
  if (userId === meId.value) return
  uni.navigateTo({ url: `/pages/chat/room?peerId=${userId}` })
}
function beijingDateKey(timestamp: number) { return new Date(timestamp + 8 * 3600000).toISOString().slice(0, 10) }
function matchesDateScope(value: string) {
  if (dateScope.value === 'all') return true
  const eventDate = value.slice(0, 10)
  if (dateScope.value === 'today') return eventDate === beijingDateKey(clockNow.value)
  if (dateScope.value === 'tomorrow') return eventDate === beijingDateKey(clockNow.value + 86400000)
  return matchesWeekend(eventDate)
}
function matchesWeekend(eventDate: string) {
  const shiftedNow = new Date(clockNow.value + 8 * 3600000)
  const weekday = shiftedNow.getUTCDay()
  const saturdayOffset = weekday === 0 ? -1 : weekday === 6 ? 0 : 6 - weekday
  const saturday = beijingDateKey(clockNow.value + saturdayOffset * 86400000)
  const sunday = beijingDateKey(clockNow.value + (saturdayOffset + 1) * 86400000)
  return eventDate === saturday || eventDate === sunday
}
function eventMonthDay(value: string) { return value.slice(5, 10).replace('-', '/') }
function eventTime(value: string) { return value.slice(11, 16) }
function eventWeekday(value: string) {
  return ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][new Date(`${value.slice(0, 10)}T00:00:00Z`).getUTCDay()]
}

function dayLabel(date: string) {
  if (date === beijingDateKey(clockNow.value)) return '今天'
  if (date === beijingDateKey(clockNow.value + 86400000)) return '明天'
  return matchesWeekend(date) ? '本周末' : eventWeekday(date)
}
function selectCategory(index: number) {
  if (!filters[index] || index === categoryIndex.value) return
  categoryIndex.value = index
  void load(false)
}
function resetFilters() {
  dateScope.value = 'all'
  selectCategory(0)
}
function publish() { uni.navigateTo({ url: '/pages/buddy/create' }) }
function open(id: string) { uni.navigateTo({ url: `/pages/buddy/detail?id=${id}` }) }
function remaining(post: BuddyPost) { return Math.max(0, post.capacity - post.joinedCount) }
function remainingLabel(post: BuddyPost) {
  const available = remaining(post)
  return available ? '剩 ' + available + ' 位' : '已满员'
}
function onModeChange(context: { value: string | number }) { selectMatching(context.value === 'matching') }
function selectMatching(open: boolean) {
  if (matchingOpen.value === open) return
  matchingOpen.value = open
  if (open) void loadMatching()
  else if (!posts.value.length && !loading.value) void load(false)
}
function stopTimer() { if (timer) clearInterval(timer); if (pulse) clearInterval(pulse); timer = undefined; pulse = undefined }
async function show() {
  visible = true
  entryError.value = false
  try {
    const user = await ensureCampus()
    if (!user || !visible) return
    if (legacyScope) { uni.redirectTo({ url: '/pages/activity/list?tab=upcoming&scope=' + legacyScope }); return }
    student.value = true
    schoolName.value = user.schoolName || ''
    meId.value = String(user.id)
    clockNow.value = Date.now()
    stopTimer()
    timer = setInterval(() => { if (!matchingOpen.value && !loading.value) void load(false) }, 60000)
    pulse = setInterval(() => { clockNow.value = Date.now() }, 1000)
    if (matchingOpen.value) await loadMatching()
    else await load(false)
  } catch (error) { entryError.value = true; console.error(error) }
}
function hide() { visible = false; stopTimer() }
onShow(show)
onHide(hide)
onUnload(hide)
</script>

<style scoped>
.buddy-page { padding-bottom: 0; }
.group { display: block; margin-top: 12px; }
.filters { display: flex; flex-direction: column; gap: 8px; padding: 12px 16px 0; }
.filter-row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
/* 人数小圆点：每个名额一个点，已加入的填品牌色（容量 6 人以内显示） */
.post-desc { display: flex; flex-direction: column; gap: 4px; }
.seats { display: flex; align-items: center; gap: 6px; font-variant-numeric: tabular-nums; }
.seat-dots { display: flex; align-items: center; gap: 3px; }
.seat { width: 6px; height: 6px; border-radius: 50%; background: var(--td-bg-color-component); }
.seat.is-filled { background: var(--td-brand-color); }
.post-icon { display: grid; place-items: center; width: 40px; height: 40px; border-radius: 50%; background: var(--td-brand-color-light); color: var(--td-brand-color); --recruit-icon-size: 20px; }
.candidate { display: flex; flex-direction: column; gap: 8px; }
.candidate-members { display: flex; flex-direction: column; gap: 10px; margin-top: 4px; }
.candidate-member { display: flex; align-items: center; gap: 10px; cursor: pointer; }
.candidate-member-text { display: flex; flex-direction: column; min-width: 0; font: var(--td-font-body-medium); }
.candidate-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 4px; }
.intent-note { display: flex; align-items: center; gap: 4px; }
</style>
