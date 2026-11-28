<template>
  <view class="page ul-page">
    <CoreProductNav active="buddy" />
    <view class="ul-page-header">
      <view><text class="ul-eyebrow">UNILINK · 校园搭子</text><text class="ul-title">找个搭子，一起出发</text><text class="ul-subtitle">把想做的事，变成有人一起的小计划。</text></view>
      <button v-if="student" class="ul-primary publish-btn" @click="publish"><text>＋</text> 发起搭子局</button>
    </view>
    <view class="campus-banner">
      <view><text class="banner-title">同一个校园，找到同频的你</text><text class="banner-copy">从一顿饭、一场球，到一次顺路的拼车。</text><view class="banner-tags"><text>✓ 同校伙伴</text><text>✓ 真实认证</text><text>✓ 赴约有记录</text></view></view>
      <view class="banner-art" aria-hidden="true"><view class="art-ticket ticket-study">📖<text>一起自习</text></view><view class="art-ticket ticket-car">🚘<text>顺路同行</text></view></view>
    </view>
    <view v-if="student" class="matching-entry">
      <view><text class="matching-entry-label">不知道找谁？</text><text class="matching-entry-copy">发布时间与兴趣意向，让系统组合候选搭子。</text></view>
      <button class="ul-secondary" @click="matchingOpen = !matchingOpen">{{ matchingOpen ? '收起智能成局' : '试试智能成局' }}</button>
    </view>
    <view v-if="student && matchingOpen" class="ul-panel matching-panel">
      <view class="ul-row matching-heading"><view><text class="ul-eyebrow">AI MATCHING</text><text class="ul-section-title">智能成局</text><text class="ul-help">意向和智能招募帖子走同一条候选路线；选定后按首次选择锁定。</text></view><view class="matching-actions"><button class="ul-secondary" :disabled="matchingLoading" @click="loadMatching">↻ 候选组</button><button class="ul-primary" @click="openIntentForm">＋ 发布意向</button></view></view>
      <view class="matching-columns">
        <view class="matching-column"><view class="ul-row"><text class="column-title">我的意向</text><text class="ul-muted">{{ activeIntents.length }} 条有效</text></view><view v-if="activeIntents.length" class="intent-list"><view v-for="intent in activeIntents" :key="intent.id" class="intent-row"><view><text class="intent-project">{{ intent.activityProject }}</text><text class="ul-help">{{ beijingTime(intent.timeWindows[0].start) }} · {{ intent.minimumPeople }}–{{ intent.maximumPeople }} 人</text><view class="mini-tags"><text v-for="keyword in intent.keywords" :key="keyword" class="ul-tag ul-tag--gray">{{ keyword }}</text></view></view><button class="text-danger" @click="removeIntent(intent.id)">撤销</button></view></view><text v-else class="matching-empty">发布你想做的事，系统会同时匹配其他意向和帖子。</text></view>
        <view class="matching-column"><view class="ul-row"><text class="column-title">候选组</text><text class="ul-muted">可同时进入多个候选组</text></view><view v-if="candidateGroups.length" class="candidate-list"><view v-for="group in candidateGroups" :key="group.id" class="candidate-card"><view class="ul-row"><view><text class="intent-project">{{ group.activityProject }}</text><text class="ul-help">建议 {{ beijingTime(group.suggestedStart) }} · 匹配 {{ Math.round(group.score * 100) }}%</text></view><text class="ul-tag" :class="group.status === 'selected' ? 'ul-tag--green' : 'ul-tag--gray'">{{ group.status === 'selected' ? '已成局' : group.myDecision === 'accepted' ? '已选择' : '待选择' }}</text></view><view class="candidate-members"><view v-for="member in group.members" :key="`${member.entityType}-${member.entityId}`" class="candidate-member" @click="openCandidateChat(member.userId)"><text class="ul-avatar mini-avatar">{{ nameInitial(member.nickname) }}</text><text>{{ member.nickname }}</text><text class="ul-muted">{{ member.entityType === 'post' ? '帖子' : '意向' }} · {{ member.keywords.slice(0, 2).join('、') }}{{ member.accepted ? ' · 已选择' : '' }}</text></view></view><view v-if="group.status === 'active' && group.myDecision !== 'accepted'" class="candidate-actions"><button class="ul-secondary" :disabled="matchingLoading" @click="decideGroup(group, 'reject')">暂不合适</button><button class="ul-primary" :disabled="matchingLoading || group.selectedElsewhere" @click="decideGroup(group, 'accept')">选择这个组</button></view><text v-else-if="group.status === 'selected'" class="selected-note">成员均已确认，点击成员即可私聊沟通细节。</text></view></view><text v-else class="matching-empty">暂时没有合适候选。策略会等待更多同校意向，不会为了展示强行成组。</text></view>
      </view>
    </view>
    <view v-if="mode === 'active'" class="date-filter" aria-label="活动日期筛选">
      <button v-for="scope in dateScopes" :key="scope.value" :class="{ active: dateScope === scope.value }" @click="dateScope = scope.value">{{ scope.label }}</button>
    </view>
    <view class="list-controls">
      <view class="ul-row control-top"><view class="tabs"><button v-for="tab in tabs" :key="tab.value" :class="{ selected: mode === tab.value }" @click="switchMode(tab.value)">{{ tab.label }}</button></view><button class="ul-secondary refresh-btn" :disabled="loading" @click="load(false)">↻ 刷新</button></view>
      <view class="category-chips"><button v-for="(category, index) in filters" :key="category.value" class="ul-chip" :class="{ 'is-active': categoryIndex === index }" @click="selectCategory(index)"><text v-if="category.icon">{{ category.icon }}</text>{{ category.label }}</button></view>
    </view>
    <view class="ul-row list-caption"><text class="ul-section-title">{{ tabs.find(tab => tab.value === mode)?.label }}</text><text class="ul-muted">北京时间 · 人数含发起人</text></view>
    <view v-if="loadError" class="ul-panel ul-state"><text class="ul-state-symbol">↻</text><text class="ul-state-title">暂时没加载出来</text><text class="ul-muted">请重试，或稍后再来看看。</text><button class="ul-secondary" @click="load(false)">重新加载</button></view>
    <view v-else class="post-grid">
      <view v-for="post in visiblePosts" :key="post.id" class="ul-panel post-card" @click="open(post.id)">
        <view class="recruit-poster" :class="`recruit-poster--${post.category}`">
          <view class="poster-orb poster-orb--one" />
          <view class="poster-orb poster-orb--two" />
          <view class="poster-topline">
            <text>UNILINK · CAMPUS PLAN</text>
            <text class="poster-status">{{ statusLabel(post) }}</text>
          </view>
          <view class="poster-content">
            <text class="poster-category">{{ categoryIcon(post.category) }} {{ categoryLabel(post.category) }} · {{ post.activityProject || '校园计划' }}</text>
            <text class="post-title">{{ post.title }}</text>
          </view>
          <view class="poster-meta">
            <text>◷ {{ eventMonthDay(post.activityTime) }} {{ eventWeekday(post.activityTime) }} · {{ eventTime(post.activityTime) }}</text>
            <text>⌖ {{ post.locationText }}</text>
            <text>♧ {{ post.joinedCount }}/{{ post.capacity }} 人</text>
          </view>
        </view>
        <view class="post-body">
          <view class="post-tags"><text v-if="post.activityProject" class="ul-tag">{{ post.activityProject }}</text><text class="ul-tag ul-tag--gray">{{ thresholdLabel(post.threshold) }}</text><text v-if="post.smartRecruitment" class="ul-tag ul-tag--green">智能招募</text></view>
          <view class="capacity-row"><text>{{ post.joinedCount >= post.minimumPeople ? '已达到成局人数' : `还差 ${post.minimumPeople - post.joinedCount} 人成局` }}</text><text class="capacity-number">{{ post.capacity - post.joinedCount > 0 ? `还可加入 ${post.capacity - post.joinedCount} 人` : '伙伴已集结' }}</text></view>
          <view class="ul-progress"><view class="ul-progress-fill" :style="{ width: `${Math.min(post.joinedCount / post.capacity * 100, 100)}%` }" /></view>
          <view class="post-footer"><view class="author"><text class="ul-avatar">{{ nameInitial(post.authorNickname) }}</text><view><text class="author-name">{{ post.authorNickname }}</text><text class="ul-muted">赴约 {{ post.authorSuccessCount }} 次 · 鸽过 {{ post.authorNoShowCount }} 次</text></view></view><button class="card-link" @click.stop="open(post.id)">查看活动 <text>→</text></button></view>
        </view>
      </view>
    </view>
    <view v-if="!visiblePosts.length && !loading && !loadError" class="ul-panel ul-state"><text class="ul-state-symbol">{{ mode === 'active' ? '✦' : '◷' }}</text><text class="ul-state-title">{{ mode === 'active' ? '下一场相遇，等你发起' : '这里还没有搭子局' }}</text><text class="ul-muted">{{ mode === 'active' ? '换个活动类型看看，或邀请同校伙伴一起出发。' : '参加或发起的活动，会在这里留下记录。' }}</text><button v-if="student && mode === 'active'" class="ul-primary" @click="publish">发起一个搭子局</button></view>
    <button v-if="posts.length < total && !loadError" class="ul-secondary load-more" :disabled="loading" @click="load(true)">加载更多搭子局</button>
    <text v-if="loading" class="loading-text">正在寻找同频的伙伴…</text>
    <view v-if="intentFormVisible" class="intent-mask">
      <view class="ul-panel intent-form">
        <view class="ul-row"><view><text class="ul-section-title">发布匹配意向</text><text class="ul-help">地点和距离不进入算法，成组后再在详情或私聊中核对。</text></view><button class="close-form" @click="intentFormVisible = false">×</button></view>
        <view class="ul-field"><text class="ul-label">活动类型</text><view class="category-chips"><button v-for="(category, index) in categories" :key="category.value" class="ul-chip" :class="{ 'is-active': intentCategoryIndex === index }" @click="changeIntentCategory(index)">{{ category.icon }} {{ category.label }}</button></view></view>
        <view class="ul-field"><text class="ul-label">具体项目</text><picker :range="intentCategory.projects" :value="intentProjectIndex" @change="intentProjectIndex = Number($event.detail.value)"><view class="ul-input">{{ intentCategory.projects[intentProjectIndex] }}</view></picker></view>
        <view class="ul-grid-two"><view class="ul-field"><text class="ul-label">可开始时间</text><BusinessDateTime v-model="intentStart" /></view><view class="ul-field"><text class="ul-label">可结束时间</text><BusinessDateTime v-model="intentEnd" /></view></view>
        <view class="ul-grid-two"><view class="ul-field"><text class="ul-label">最少人数</text><input v-model="intentMinimum" class="ul-input" type="number"></view><view class="ul-field"><text class="ul-label">最多人数</text><input v-model="intentMaximum" class="ul-input" type="number"></view></view>
        <view class="ul-field"><text class="ul-label">最晚确定时间</text><BusinessDateTime v-model="intentDeadline" /></view>
        <view class="ul-field"><text class="ul-label">关键词（1–5 个）</text><view class="category-chips"><button v-for="keyword in intentCategory.keywords" :key="keyword" class="ul-chip" :class="{ 'is-active': intentKeywords.includes(keyword) }" @click="toggleIntentKeyword(keyword)">{{ keyword }}</button></view></view>
        <view class="organizer-switch"><view><text class="ul-label">我愿意组织</text><text class="ul-help">没有帖子发起人时，可由愿意组织的成员承接。</text></view><switch :checked="intentOrganizer" color="#6373d7" @change="changeIntentOrganizer" /></view>
        <view class="form-actions"><button class="ul-secondary" @click="intentFormVisible = false">取消</button><button class="ul-primary" :disabled="matchingLoading" @click="submitIntent">{{ matchingLoading ? '提交中…' : '提交意向' }}</button></view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import BusinessDateTime from '@/components/BusinessDateTime.vue'
import CoreProductNav from '@/components/CoreProductNav.vue'
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { cancelIntent, categories, createIntent, decideCandidateGroup, listCandidateGroups, listIntents, thresholdLabel, categoryIcon, categoryLabel, nameInitial, beijingTime, hasStarted, listBuddies, type BuddyMode, type BuddyPost, type BuddyIntent, type CandidateGroup } from '@/api/buddy'
import { ensureCampus } from './guard'

const tabs: { value: BuddyMode; label: string }[] = [
  { value: 'active', label: '正在招募' }, { value: 'participating', label: '我参加的' }, { value: 'mine', label: '我发起的' },
]
const filters = [{ value: '', label: '全部', icon: '' }, ...categories]
const mode = ref<BuddyMode>('active')
type DateScope = 'all' | 'today' | 'tomorrow' | 'weekend'
const dateScopes: { value: DateScope; label: string }[] = [
  { value: 'all', label: '全部日期' }, { value: 'today', label: '今天' }, { value: 'tomorrow', label: '明天' }, { value: 'weekend', label: '本周末' },
]
const dateScope = ref<DateScope>('all')
const categoryIndex = ref(0)
const student = ref(false)
const meId = ref('')
const posts = ref<BuddyPost[]>([])
const intents = ref<BuddyIntent[]>([])
const candidateGroups = ref<CandidateGroup[]>([])
const matchingLoading = ref(false)
const matchingOpen = ref(false)
const intentFormVisible = ref(false)
const intentCategoryIndex = ref(0)
const intentProjectIndex = ref(0)
const intentCategory = computed(() => categories[intentCategoryIndex.value])
const activeIntents = computed(() => intents.value.filter(intent => intent.status === 'active'))
const intentStart = ref('')
const intentEnd = ref('')
const intentDeadline = ref('')
const intentMinimum = ref('2')
const intentMaximum = ref('4')
const intentOrganizer = ref(false)
const intentKeywords = ref<string[]>([categories[0].keywords[0]])
const loading = ref(false)
const loadError = ref(false)
const total = ref(0)
const clockNow = ref(Date.now())
const visiblePosts = computed(() => posts.value.filter(post => {
  if (mode.value !== 'active') return true
  return new Date(`${post.activityTime}+08:00`).getTime() > clockNow.value && matchesDateScope(post.activityTime)
}))
onLoad(options => { if (options?.mode === 'participating') mode.value = 'participating' })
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
    const result = await listBuddies(mode.value, filters[categoryIndex.value].value, nextPage)
    if (requestRevision !== revision) return
    posts.value = more ? [...posts.value, ...result.items] : result.items
    total.value = result.total; page = nextPage
  } catch (error) { if (requestRevision === revision) loadError.value = true; console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
function future(hours: number) { return new Date(Date.now() + (hours + 8) * 3600000).toISOString().slice(0, 19) }
function openIntentForm() {
  intentStart.value = future(24); intentEnd.value = future(26); intentDeadline.value = future(12)
  intentMinimum.value = '2'; intentMaximum.value = '4'; intentOrganizer.value = false
  intentCategoryIndex.value = 0; intentProjectIndex.value = 0; intentKeywords.value = [categories[0].keywords[0]]
  intentFormVisible.value = true
}
function changeIntentCategory(index: number) {
  intentCategoryIndex.value = index; intentProjectIndex.value = 0; intentKeywords.value = [categories[index].keywords[0]]
}
function changeIntentOrganizer(e: Event) { intentOrganizer.value = (e as Event & { detail: { value: boolean } }).detail.value }
function toggleIntentKeyword(keyword: string) {
  if (intentKeywords.value.includes(keyword)) { intentKeywords.value = intentKeywords.value.filter(item => item !== keyword); return }
  if (intentKeywords.value.length >= 5) { uni.showToast({ title: '最多选择 5 个关键词', icon: 'none' }); return }
  intentKeywords.value = [...intentKeywords.value, keyword]
}
async function loadMatching() {
  if (!student.value || matchingLoading.value) return
  matchingLoading.value = true
  try { [intents.value, candidateGroups.value] = await Promise.all([listIntents(), listCandidateGroups()]) }
  catch (error) { console.error(error) }
  finally { matchingLoading.value = false }
}
async function submitIntent() {
  const minimum = Number(intentMinimum.value), maximum = Number(intentMaximum.value)
  if (!intentStart.value || !intentEnd.value || !intentDeadline.value || !intentKeywords.value.length || !Number.isInteger(minimum) || !Number.isInteger(maximum) || minimum < 2 || maximum < minimum) {
    uni.showToast({ title: '请补全时间、人数和关键词', icon: 'none' }); return
  }
  if (new Date(`${intentEnd.value}+08:00`).getTime() <= new Date(`${intentStart.value}+08:00`).getTime() || new Date(`${intentDeadline.value}+08:00`).getTime() > new Date(`${intentStart.value}+08:00`).getTime()) {
    uni.showToast({ title: '结束时间须晚于开始，截止时间不能晚于开始', icon: 'none' }); return
  }
  matchingLoading.value = true
  try {
    await createIntent({ activityCategory: intentCategory.value.value, activityProject: intentCategory.value.projects[intentProjectIndex.value], timeWindows: [{ start: intentStart.value, end: intentEnd.value }], minimumPeople: minimum, maximumPeople: maximum, matchingDeadline: intentDeadline.value, organizerWillingness: intentOrganizer.value, keywords: intentKeywords.value })
    intentFormVisible.value = false
    intents.value = await listIntents(); candidateGroups.value = await listCandidateGroups()
    uni.showToast({ title: '意向已进入匹配', icon: 'success' })
  } catch (error) { console.error(error) }
  finally { matchingLoading.value = false }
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
function switchMode(value: BuddyMode) { mode.value = value; dateScope.value = 'all'; load(false) }
function selectCategory(index: number) { categoryIndex.value = index; load(false) }
function publish() { uni.navigateTo({ url: '/pages/buddy/create' }) }
function open(id: string) { uni.navigateTo({ url: `/pages/buddy/detail?id=${id}` }) }
function statusLabel(post: BuddyPost) {
  if (hasStarted(post.activityTime)) {
    return clockNow.value < new Date(`${post.confirmDeadline}+08:00`).getTime() ? '已结束，可确认赴约' : '已结束'
  }
  return post.status === 'full' ? '已满' : '招募中'
}
function stopTimer() { if (timer) clearInterval(timer); if (pulse) clearInterval(pulse); timer = undefined; pulse = undefined }
onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    student.value = user.identity === 'student'
    meId.value = String(user.id)
    await Promise.all([load(false), loadMatching()]); stopTimer()
    timer = setInterval(() => { if (!loading.value) load(false) }, 60000)
    pulse = setInterval(() => { clockNow.value = Date.now() }, 1000)
  } catch (error) { console.error(error) }
})
onHide(stopTimer)
onUnload(stopTimer)
</script>

<style scoped src="./buddy-ui.css"></style>
<style scoped>
.publish-btn { flex-shrink: 0; }
.campus-banner { position: relative; display: flex; align-items: center; justify-content: space-between; gap: 28px; min-height: 178px; padding: 30px 34px; border-radius: 23px; background: linear-gradient(115deg, #eef1ff, #e8ecff 65%, #e7f3fc); overflow: hidden; }
.banner-title { display: block; font-size: 23px; font-weight: 700; color: #3b488a; }
.banner-copy { display: block; margin-top: 9px; font-size: 13px; color: #6a7ba3; }
.banner-tags { display: flex; flex-wrap: wrap; gap: 20px; margin-top: 23px; font-size: 11px; color: #687aa0; }
.banner-art { position: relative; width: 235px; height: 155px; flex-shrink: 0; }
.art-ticket { position: absolute; display: flex; flex-direction: column; align-items: center; justify-content: center; width: 108px; height: 125px; border: 5px solid #fff; border-radius: 18px; background: #fff8e8; box-shadow: 0 14px 30px rgba(78, 94, 160, .1); font-size: 37px; transform: rotate(-12deg); }
.art-ticket text { margin-top: 9px; font-size: 11px; color: #7781a0; }
.ticket-study { left: 25px; top: 5px; }.ticket-car { right: 10px; top: 17px; background: #f0fbf7; transform: rotate(12deg); }
.list-controls { display: flex; flex-direction: column; gap: 18px; }.tabs { display: flex; gap: 4px; padding: 5px; border-radius: 13px; background: #eaeef6; }
.tabs button { margin: 0; padding: 0 21px; height: 37px; line-height: 37px; border-radius: 9px; background: transparent; color: #7e889e; font-size: 13px; }.tabs button::after { border: none; }
.tabs .selected { background: #fff; color: #4b5edb; font-weight: 600; box-shadow: 0 2px 7px rgba(50, 66, 114, .07); }
.refresh-btn { min-height: 39px; padding: 0 15px; font-size: 12px; }.category-chips { display: flex; flex-wrap: wrap; gap: 9px; }.list-caption { margin-top: 3px; }
.post-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 20px; }.post-grid:empty { display: none; }
.post-card { cursor: pointer; transition: border-color .2s, box-shadow .2s; }.category-label { display: flex; align-items: center; gap: 9px; font-size: 12px; color: #718099; }.category-symbol { display: flex; align-items: center; justify-content: center; width: 35px; height: 35px; border-radius: 10px; background: #f7f8fc; font-size: 20px; }
.post-title { display: block; margin-top: 18px; color: #26324d; font-size: 19px; font-weight: 700; line-height: 1.5; overflow-wrap: anywhere; }.post-tags { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 11px; }
.post-meta { display: flex; flex-direction: column; gap: 10px; margin: 23px 0; color: #66758e; font-size: 13px; }.post-meta view { display: flex; gap: 11px; align-items: flex-start; }.post-meta text:last-child { min-width: 0; overflow-wrap: anywhere; }.meta-symbol { color: #9aa5bc; font-size: 17px; line-height: 1.3; width: 16px; flex-shrink: 0; }
.capacity-row { display: flex; justify-content: space-between; flex-wrap: wrap; gap: 8px; margin-bottom: 10px; color: #7c8ba2; font-size: 11px; }.capacity-number { color: #6473db; font-weight: 700; }
.post-footer { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding-top: 19px; margin-top: 22px; border-top: 1px solid #f0f2f7; }.author { display: flex; align-items: center; gap: 10px; min-width: 0; }.author-name { display: block; color: #627089; font-size: 12px; font-weight: 600; overflow-wrap: anywhere; }.author .ul-muted { display: block; margin-top: 3px; font-size: 10px; }.card-link { flex-shrink: 0; display: flex; gap: 8px; align-items: center; padding: 6px 2px 6px 8px; margin: 0; background: transparent; color: #6979df; font-size: 12px; line-height: 1.5; }.card-link::after { border: none; }
.load-more { align-self: center; }.loading-text { text-align: center; color: #929db3; font-size: 12px; }
.matching-panel { padding: 27px 30px; }.matching-heading { align-items: flex-start; }.matching-heading .ul-section-title { display: block; margin-top: 5px; }.matching-heading .ul-help { display: block; margin-top: 6px; }.matching-actions { display: flex; gap: 9px; }.matching-actions button { min-height: 38px; font-size: 12px; }.matching-columns { display: grid; grid-template-columns: minmax(0, .8fr) minmax(0, 1.2fr); gap: 18px; margin-top: 24px; }.matching-column { min-width: 0; padding: 18px; border-radius: 15px; background: #f8f9fd; }.column-title { color: #596882; font-size: 13px; font-weight: 700; }.intent-list, .candidate-list { display: flex; flex-direction: column; gap: 10px; margin-top: 13px; }.intent-row, .candidate-card { padding: 14px; border: 1px solid #e8ecf4; border-radius: 12px; background: #fff; }.intent-row { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }.intent-project { display: block; color: #4f5e78; font-size: 13px; font-weight: 700; }.intent-row .ul-help, .candidate-card .ul-help { display: block; margin-top: 5px; }.mini-tags { display: flex; flex-wrap: wrap; gap: 5px; margin-top: 8px; }.mini-tags .ul-tag { font-size: 9px; }.text-danger, .close-form { margin: 0; padding: 2px 4px; background: transparent; color: #c47a7a; font-size: 11px; line-height: 1.5; }.text-danger::after, .close-form::after { border: none; }.matching-empty { display: block; margin-top: 16px; color: #98a2b4; font-size: 11px; line-height: 1.8; }.candidate-members { display: flex; flex-wrap: wrap; gap: 12px; margin-top: 13px; }.candidate-members > view { display: grid; grid-template-columns: auto auto; align-items: center; column-gap: 7px; }.candidate-member { cursor: pointer; }.candidate-members .ul-muted { grid-column: 2; font-size: 9px; }.mini-avatar { grid-row: 1 / span 2; width: 27px; height: 27px; font-size: 10px; }.candidate-actions, .form-actions { display: flex; justify-content: flex-end; gap: 9px; margin-top: 14px; }.candidate-actions button, .form-actions button { min-height: 36px; font-size: 11px; }.selected-note { display: block; margin-top: 12px; color: #65a087; font-size: 10px; }.intent-mask { position: fixed; inset: 0; z-index: 30; display: flex; align-items: center; justify-content: center; padding: 20px; background: rgba(31, 42, 67, .42); }.intent-form { width: min(720px, 100%); max-height: calc(100vh - 40px); padding: 25px; overflow-y: auto; }.intent-form > .ul-field, .intent-form > .ul-grid-two, .organizer-switch { margin-top: 18px; }.close-form { color: #7d879b; font-size: 24px; }.organizer-switch { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
@media (hover: hover) { .post-card:hover { border-color: #c9d1ff; box-shadow: 0 9px 30px rgba(61, 80, 145, .08); } }
@media (max-width: 760px) { .post-grid, .matching-columns { grid-template-columns: minmax(0, 1fr); }.banner-art { width: 170px; }.art-ticket { width: 88px; height: 105px; }.ticket-study { left: 0; } }
@media (max-width: 600px) { .ul-page-header { flex-direction: column; }.publish-btn { align-self: flex-start; min-height: 42px; }.campus-banner { padding: 20px 22px; min-height: 0; }.banner-title { font-size: 18px; }.banner-copy { max-width: 240px; font-size: 12px; }.banner-art { display: none; }.banner-tags { gap: 12px; font-size: 10px; margin-top: 17px; }.tabs { flex: 1; }.tabs button { flex: 1; padding: 0 8px; font-size: 12px; }.control-top { gap: 8px; }.refresh-btn { padding: 0 10px; }.category-chips { gap: 7px; }.ul-chip { padding: 0 11px; font-size: 12px; }.list-caption .ul-muted { font-size: 10px; }.post-card { padding: 23px; }.matching-panel { padding: 21px; }.matching-heading { flex-direction: column; gap: 14px; }.matching-actions { width: 100%; }.matching-actions button { flex: 1; }.intent-form { padding: 20px; }.intent-form .ul-grid-two { grid-template-columns: minmax(0, 1fr); } }

/* Meetup-inspired event discovery */
.campus-banner { min-height: 154px; background: linear-gradient(120deg, var(--ul-primary-soft, #dcefe4), #f7fbf8 64%, var(--ul-sun-soft, #fff0c9)); }
.banner-title { color: #205f49; }
.banner-copy, .banner-tags { color: #5e776b; }
.matching-entry { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 15px 18px; border: 1px solid #dce5df; border-radius: 15px; background: #fff; }
.matching-entry-label, .matching-entry-copy { display: block; }
.matching-entry-label { color: #344b40; font-size: 14px; font-weight: 650; }
.matching-entry-copy { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 11px; }
.matching-entry .ul-secondary { min-height: 38px; flex-shrink: 0; font-size: 11px; }
.date-filter { display: flex; gap: 8px; overflow-x: auto; padding-bottom: 2px; }
.date-filter button { flex: none; min-height: 39px; margin: 0; padding: 0 17px; color: #6c7a72; background: #fff; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 999px; font-size: 12px; line-height: 39px; }
.date-filter button::after { border: 0; }
.date-filter button.active { color: #fff; background: var(--ul-primary, #247258); border-color: var(--ul-primary, #247258); box-shadow: 0 7px 18px rgba(36, 114, 88, .16); }
.list-controls { gap: 13px; }
.post-grid { grid-template-columns: minmax(0, 1fr); gap: 16px; max-width: 960px; }
.post-card { display: grid; grid-template-columns: minmax(0, 1.2fr) minmax(300px, .8fr); gap: 0; padding: 0; overflow: hidden; border: 0; border-radius: 12px; box-shadow: 0 16px 40px rgba(35, 68, 54, .1); }
.recruit-poster { position: relative; display: flex; flex-direction: column; justify-content: space-between; min-height: 270px; padding: 23px 25px; overflow: hidden; color: #fff; background: linear-gradient(145deg, #327896, #317869 55%, #506d9a); }
.recruit-poster--meal { background: linear-gradient(145deg, #ef8a4f, #df6458 54%, #a84f71); }
.recruit-poster--sport { background: linear-gradient(145deg, #e97059, #d75472 54%, #7453a7); }
.recruit-poster--study { background: linear-gradient(145deg, #4d83d1, #6670bd 56%, #73569d); }
.recruit-poster--carpool { background: linear-gradient(145deg, #247258, #2e7b78 56%, #3d6f9a); }
.recruit-poster--leisure { background: linear-gradient(145deg, #7f54ad, #b85693 52%, #da626f); }
.recruit-poster--campus { background: linear-gradient(145deg, #327896, #317869 55%, #506d9a); }
.poster-orb { position: absolute; border-radius: 50%; background: rgba(255,255,255,.1); pointer-events: none; }
.poster-orb--one { top: -74px; right: -48px; width: 210px; height: 210px; }
.poster-orb--two { right: 64px; bottom: -98px; width: 168px; height: 168px; background: rgba(255,255,255,.065); }
.poster-topline, .poster-meta { position: relative; z-index: 1; display: flex; align-items: center; flex-wrap: wrap; gap: 7px; }
.poster-topline { justify-content: space-between; font-size: 9px; font-weight: 700; letter-spacing: 1.4px; }
.poster-status { padding: 5px 9px; background: rgba(255,255,255,.15); border: 1px solid rgba(255,255,255,.08); border-radius: 999px; letter-spacing: 0; }
.poster-content { position: relative; z-index: 1; margin: 27px 0 23px; }
.poster-category { display: inline-flex; max-width: 100%; padding: 6px 10px; background: rgba(255,255,255,.16); border-radius: 999px; box-sizing: border-box; font-size: 10px; overflow-wrap: anywhere; }
.recruit-poster .post-title { display: block; margin-top: 12px; color: #fff; font-size: 27px; font-weight: 750; line-height: 1.25; letter-spacing: -.5px; overflow-wrap: anywhere; }
.poster-meta text { max-width: 100%; padding: 5px 9px; background: rgba(255,255,255,.13); border-radius: 999px; box-sizing: border-box; font-size: 9px; overflow-wrap: anywhere; }
.post-body { display: flex; flex-direction: column; min-width: 0; padding: 22px; background: #fff; }
.post-tags { margin-top: 0; }
.capacity-row { margin: auto 0 10px; padding-top: 20px; }
.post-footer { margin-top: 15px; padding-top: 14px; }
.card-link { color: var(--ul-primary, #247258); }
.matching-panel { border-top: 3px solid var(--ul-primary, #247258); }

@media (max-width: 760px) {
  .post-card { grid-template-columns: minmax(0, 1fr); }
  .recruit-poster { min-height: 235px; }
}
@media (max-width: 600px) {
  .campus-banner { display: none; }
  .matching-entry { align-items: center; flex-direction: row; padding: 12px 13px; }
  .matching-entry-copy { display: none; }
  .matching-entry .ul-secondary { width: auto; padding: 0 13px; }
  .recruit-poster { min-height: 220px; padding: 20px 18px; }
  .recruit-poster .post-title { font-size: 24px; }
  .poster-content { margin: 23px 0 19px; }
  .post-body { padding: 18px; }
  .post-footer { align-items: flex-end; }
  .author .ul-muted { max-width: 145px; }
}
</style>
