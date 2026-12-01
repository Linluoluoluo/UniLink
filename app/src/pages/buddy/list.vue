<template>
  <view class="page ul-page recruitment-page buddy-page">
    <view class="recruitment-heading">
      <view class="recruitment-label">
        <view v-if="student" class="recruitment-context">
          <RecruitmentIcon name="place" /> <text>{{ schoolName || '校园' }}</text>
        </view>
        <text class="ul-title">找同伴</text>
      </view>
      <button v-if="student" class="ul-primary recruitment-action" @click="publish"><RecruitmentIcon name="plus" />发起邀约</button>
    </view>
    <template v-if="student">
      <view class="recruitment-switch" aria-label="找同伴方式">
        <button :aria-pressed="!matchingOpen" @click="selectMatching(false)">招募中</button>
        <button :aria-pressed="matchingOpen" @click="selectMatching(true)"><RecruitmentIcon name="sparkle" />智能成局</button>
      </view>
      <view v-if="matchingOpen" class="ul-panel matching-panel">
        <view class="ul-row matching-heading"><view><text class="ul-section-title">智能成局</text></view><view class="matching-actions"><button class="ul-secondary" :disabled="matchingLoading" @click="loadMatching">刷新候选</button><button class="ul-primary recruitment-action" @click="openIntentForm">＋ 发布意向</button></view></view>
        <view class="matching-columns">
          <view class="matching-column"><view class="ul-row"><text class="column-title">我的意向</text><text class="ul-muted">{{ activeIntents.length }} 条有效</text></view><view v-if="activeIntents.length" class="intent-list"><view v-for="intent in activeIntents" :key="intent.id" class="intent-row"><view><text class="intent-project">{{ intent.activityProject }}</text><text class="ul-help">{{ beijingTime(intent.timeWindows[0].start) }} · {{ intent.minimumPeople }}–{{ intent.maximumPeople }} 人</text><view class="mini-tags"><text v-for="keyword in intent.keywords" :key="keyword" class="ul-tag ul-tag--gray">{{ keyword }}</text></view></view><button class="text-danger" @click="removeIntent(intent.id)">撤销</button></view></view><text v-else class="matching-empty">发布你想做的事，系统会同时匹配其他意向和帖子。</text></view>
          <view class="matching-column"><view class="ul-row"><text class="column-title">候选组</text><text class="ul-muted">可同时进入多个候选组</text></view><view v-if="candidateGroups.length" class="candidate-list"><view v-for="group in candidateGroups" :key="group.id" class="candidate-card"><view class="ul-row"><view><text class="intent-project">{{ group.activityProject }}</text><text class="ul-help">建议 {{ beijingTime(group.suggestedStart) }} · 匹配 {{ Math.round(group.score * 100) }}%</text></view><text class="ul-tag" :class="group.status === 'selected' ? 'ul-tag--green' : 'ul-tag--gray'">{{ group.status === 'selected' ? '已成局' : group.myDecision === 'accepted' ? '已选择' : '待选择' }}</text></view><view class="candidate-members"><view v-for="member in group.members" :key="`${member.entityType}-${member.entityId}`" class="candidate-member" @click="openCandidateChat(member.userId)"><UserAvatar class="mini-avatar" :user-id="member.userId" :nickname="member.nickname" :size="27" /><text>{{ member.nickname }}</text><text class="ul-muted">{{ member.entityType === 'post' ? '帖子' : '意向' }} · {{ member.keywords.slice(0, 2).join('、') }}{{ member.accepted ? ' · 已选择' : '' }}</text></view></view><view v-if="group.status === 'active' && group.myDecision !== 'accepted'" class="candidate-actions"><button class="ul-secondary" :disabled="matchingLoading" @click="decideGroup(group, 'reject')">暂不合适</button><button class="ul-primary recruitment-action" :disabled="matchingLoading || group.selectedElsewhere" @click="decideGroup(group, 'accept')">选择这个组</button></view><text v-else-if="group.status === 'selected'" class="selected-note">成员均已确认，点击成员即可私聊沟通细节。</text></view></view><view v-else class="matching-empty"><text v-if="!activeIntents.length">发布意向后，系统会把同项目、时间重叠的同学和智能招募帖组成候选组。</text><template v-else><text class="matching-empty-title">暂时还没有同项目、时间重叠的同学</text><text>系统每分钟自动重新匹配，有人发布相近意向或智能招募帖时，候选组会出现在这里。</text><view v-if="relatedPosts.length" class="related-posts"><text class="related-title">同项目正在招募，可直接加入</text><view v-for="item in relatedPosts" :key="item.id" class="related-post" @click="open(item.id)"><view><text class="related-post-title">{{ item.title }}</text><text class="ul-help">{{ beijingTime(item.activityTime) }} · {{ item.locationText }}</text></view><text class="related-post-seat">{{ remainingLabel(item) }} ›</text></view></view></template></view></view>
        </view>
      </view>
      <template v-if="!matchingOpen">
        <view class="recruitment-filters">
          <view class="recruitment-filter-row" aria-label="活动日期筛选">
            <button v-for="scope in dateScopes" :key="scope.value" class="recruitment-filter" :aria-pressed="dateScope === scope.value" @click="dateScope = scope.value">{{ scope.label }}</button>
          </view>
          <view class="recruitment-filter-row is-types" aria-label="活动类型筛选">
            <button v-for="category in primaryCategories" :key="category.value" class="recruitment-filter" :aria-pressed="selectedCategory.value === category.value" @click="selectCategory(filters.indexOf(category))">
              <RecruitmentIcon v-if="category.value" :name="activityIcon(category.value)" />{{ filterLabel(category.value, category.label) }}
            </button>
            <picker :range="filterNames" :value="categoryIndex" @change="selectCategory(Number($event.detail.value))">
              <view class="recruitment-filter more-filter" :aria-pressed="moreSelected"><RecruitmentIcon name="filters" />{{ moreSelected ? selectedCategory.label : '更多' }}</view>
            </picker>
          </view>
        </view>
        <view v-if="loadError" class="ul-panel ul-state">
          <text class="ul-state-title">暂时无法加载同伴邀约</text>
          <button class="ul-secondary" @click="load(false)">重试</button>
        </view>
        <view v-else class="recruitment-groups">
          <view v-for="group in postGroups" :key="group.date" class="recruitment-group">
            <view class="recruitment-group-label"><text>{{ dayLabel(group.date) }}</text><text class="recruitment-group-date">{{ eventMonthDay(group.date) }}</text><view class="recruitment-group-rule" aria-hidden="true" /></view>
            <view class="recruitment-feed">
              <button v-for="post in group.posts" :key="post.id" class="recruitment-card" @click="open(post.id)">
                <view class="recruitment-mark" :class="{ 'is-neutral': post.category !== 'sport' }"><RecruitmentIcon :name="activityIcon(post.category)" /></view>
                <view class="recruitment-card-body">
                  <view class="recruitment-card-top">
                    <text class="recruitment-card-title">{{ post.title }}</text>
                    <text class="recruitment-cue" :class="{ 'is-open': remaining(post) > 1, 'is-full': !remaining(post) }">{{ remainingLabel(post) }}</text>
                  </view>
                  <view class="recruitment-card-meta">
                    <view class="recruitment-meta-item"><RecruitmentIcon name="clock" /><text>{{ eventTime(post.activityTime) }}</text></view>
                    <view class="recruitment-meta-item"><RecruitmentIcon name="place" /><text>{{ post.locationText }}</text></view>
                  </view>
                </view>
                <view class="recruitment-card-foot">
                  <view class="buddy-seats">
                    <view v-if="post.capacity <= 6" class="buddy-seat-dots" aria-hidden="true">
                      <view v-for="seat in post.capacity" :key="seat" class="buddy-seat" :class="{ 'is-filled': seat <= post.joinedCount }" />
                    </view>
                    <text>{{ post.joinedCount }}/{{ post.capacity }} 人</text>
                  </view>
                  <view class="recruitment-card-link">看详情 <RecruitmentIcon name="next" /></view>
                </view>
              </button>
            </view>
          </view>
        </view>
        <view v-if="!postGroups.length && !loading && !loadError" class="ul-panel ul-state">
          <text class="ul-state-title">{{ posts.length < total ? '已加载的活动中暂无符合条件的同伴邀约' : '当前筛选下暂无同伴邀约' }}</text>
          <button v-if="dateScope !== 'all' || categoryIndex" class="ul-secondary" @click="resetFilters">查看全部</button>
        </view>
        <button v-if="posts.length < total && !loadError" class="ul-secondary" :disabled="loading" @click="load(true)">加载更多邀约</button>
        <text v-if="loading" class="recruitment-note" role="status">正在加载同伴邀约…</text>
      </template>
      <CoreProductNav active="buddy" :student="true" recruitment />
    </template>
    <view v-else-if="entryError" class="ul-panel ul-state">
      <text class="ul-state-title">暂时无法进入找同伴</text>
      <button class="ul-secondary" @click="show">重试</button>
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
const matchingLoading = ref(false)
const matchingOpen = ref(false)
const activeIntents = computed(() => intents.value.filter(intent => intent.status === 'active'))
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
    [intents.value, candidateGroups.value] = await Promise.all([listIntents(), listCandidateGroups()])
    await loadRelatedPosts()
  }
  catch (error) { console.error(error) }
  finally { matchingLoading.value = false }
}
/** 没有候选组时，按意向的活动项目找正在招募、还能加入的普通邀约，给用户一个可直接行动的出口。 */
async function loadRelatedPosts() {
  relatedPosts.value = []
  if (candidateGroups.value.length || !activeIntents.value.length) return
  const projects = new Set(activeIntents.value.map(intent => intent.activityProject))
  const categoryValues = [...new Set(activeIntents.value.map(intent => intent.activityCategory))]
  const pages = await Promise.all(categoryValues.map(category => listBuddies('active', category, 1)))
  const now = Date.now()
  relatedPosts.value = pages.flatMap(result => result.items)
    .filter(item => item.activityProject !== null && projects.has(item.activityProject) && !item.organizer && !item.joined
      && item.joinedCount < item.capacity && new Date(`${item.activityTime}+08:00`).getTime() > now)
    .sort((a, b) => a.activityTime.localeCompare(b.activityTime))
    .slice(0, 3)
}
function removeIntent(id: string) {
  uni.showModal({ title: '撤销意向', content: '撤销后会同步从相关候选组中移除。', success: async result => {
    if (!result.confirm) return
    try { await cancelIntent(id); await loadMatching() } catch (error) { console.error(error) }
  } })
}
async function decideGroup(group: CandidateGroup, decision: 'accept' | 'reject') {
  if (matchingLoading.value) return
  matchingLoading.value = true
  try {
    await decideCandidateGroup(group.id, decision, group.version)
    intents.value = await listIntents(); candidateGroups.value = await listCandidateGroups()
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

<style scoped src="./buddy-ui.css"></style>
<style scoped src="../../components/recruitment-list.css"></style>
<style scoped>
.buddy-seats, .buddy-seat-dots { display: flex; align-items: center; gap: 5px; font-weight: 700; font-variant-numeric: tabular-nums; }
.buddy-seat-dots { gap: 2px; }
.buddy-seat { width: 5px; height: 5px; border-radius: 50%; background: var(--recruit-line); }
.buddy-seat.is-filled { background: var(--recruit-accent); }
.matching-panel { padding: 27px 30px; }.matching-heading { align-items: flex-start; }.matching-heading .ul-section-title { display: block; margin-top: 5px; }.matching-heading .ul-help { display: block; margin-top: 6px; }.matching-actions { display: flex; gap: 9px; }.matching-actions button { min-height: 38px; font-size: 12px; }.matching-columns { display: grid; grid-template-columns: minmax(0, .8fr) minmax(0, 1.2fr); gap: 18px; margin-top: 24px; }.matching-column { min-width: 0; padding: 18px; border-radius: 15px; background: var(--recruit-inactive); }.column-title { color: var(--recruit-muted); font-size: 13px; font-weight: 700; }.intent-list, .candidate-list { display: flex; flex-direction: column; gap: 10px; margin-top: 13px; }.intent-row, .candidate-card { padding: 14px; border: 1px solid var(--recruit-line); border-radius: 12px; background: var(--recruit-surface); }.intent-row { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }.intent-project { display: block; color: var(--recruit-ink); font-size: 13px; font-weight: 700; }.intent-row .ul-help, .candidate-card .ul-help { display: block; margin-top: 5px; }.mini-tags { display: flex; flex-wrap: wrap; gap: 5px; margin-top: 8px; }.mini-tags .ul-tag { font-size: 9px; }.text-danger { margin: 0; padding: 2px 4px; background: transparent; color: #c47a7a; font-size: 11px; line-height: 1.5; }.text-danger::after { border: none; }.matching-empty { display: block; margin-top: 16px; color: var(--recruit-muted); font-size: 11px; line-height: 1.8; }.candidate-members { display: flex; flex-wrap: wrap; gap: 12px; margin-top: 13px; }.candidate-members > view { display: grid; grid-template-columns: auto auto; align-items: center; column-gap: 7px; }.candidate-member { cursor: pointer; }.candidate-members .ul-muted { grid-column: 2; font-size: 9px; }.mini-avatar { grid-row: 1 / span 2; width: 27px; height: 27px; font-size: 10px; }.candidate-actions { display: flex; justify-content: flex-end; gap: 9px; margin-top: 14px; }.candidate-actions button { min-height: 36px; font-size: 11px; }.selected-note { display: block; margin-top: 12px; color: var(--recruit-on-open); font-size: 10px; }
.matching-panel { border-top: 3px solid var(--recruit-accent); }
.matching-empty > text { display: block; }
.matching-empty-title { margin-bottom: 4px; color: var(--recruit-ink); font-size: 12px; font-weight: 700; }
.related-posts { display: flex; flex-direction: column; gap: 8px; margin-top: 14px; }
.related-title { color: var(--recruit-muted); font-size: 11px; font-weight: 700; }
.related-post { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 11px 13px; border: 1px solid var(--recruit-line); border-radius: 12px; background: var(--recruit-surface); cursor: pointer; }
.related-post-title { display: block; color: var(--recruit-ink); font-size: 12px; font-weight: 700; line-height: 1.5; }
.related-post .ul-help { display: block; margin-top: 2px; }
.related-post-seat { flex-shrink: 0; color: var(--recruit-on-open); font-size: 11px; font-weight: 700; }
@media (max-width: 620px) {
  .matching-panel { padding: 16px; }
  .matching-columns { grid-template-columns: minmax(0, 1fr); gap: 10px; margin-top: 14px; }
  .matching-column { padding: 12px; }
  .matching-heading { flex-direction: column; align-items: flex-start; gap: 10px; }
  .matching-actions { width: 100%; }
  .matching-actions button { flex: 1; }
  .candidate-actions button { flex: 1; padding: 0 9px; }
}
</style>
