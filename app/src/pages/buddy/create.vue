<template>
  <PublishComposer
    palette="strawberry"
    page-title="发起邀约"
    action="发布邀约"
    :headline="title.trim() || '发起同伴邀约'"
    :kind="activitySummary"
    :mark="selectedCategory.icon"
    :steps="steps"
    fallback="/pages/buddy/list"
    :disabled="!allowed"
    :busy="saving"
    @publish="submit"
  >
    <PublishSection title="活动内容" icon="tag" tone="activity" :summary="activitySummary" :open="activeStep === 0" :done="steps[0]" @toggle="activateStep(0)">
      <view class="pub-field">
        <text>活动名称</text>
        <input v-model="title" class="pub-control" :class="{ 'is-invalid': errors.title }" maxlength="80" aria-label="活动名称" :placeholder="selectedCategory.titleExample" @input="clearError('title')">
        <text v-if="errors.title" class="pub-error" role="alert">{{ errors.title }}</text>
      </view>
      <view class="pub-field">
        <text>活动类型</text>
        <view class="pub-options">
          <button v-for="(category, index) in categories" :key="category.value" class="pub-choice" :aria-pressed="categoryIndex === index" @click="changeCategory(index)">
            <RecruitmentIcon :name="category.icon" />{{ category.label }}
          </button>
        </view>
      </view>
      <view class="pub-field">
        <text>具体项目</text>
        <picker :range="selectedCategory.projects" :value="projectIndex" @change="projectIndex = Number($event.detail.value)">
          <view class="pub-control pub-date-tile"><view aria-hidden="true"><RecruitmentIcon name="tag" /></view><text>{{ selectedProject }}</text></view>
        </picker>
      </view>
    </PublishSection>
    <PublishSection title="时间地点" icon="calendar" tone="schedule" :summary="timeLocationSummary" :missing="!steps[1]" :open="activeStep === 1" :done="steps[1]" @toggle="activateStep(1)">
      <PublishDateTime v-model:date="date" v-model:time="time" label="开始时间" />
      <text v-if="errors.time" class="pub-error" role="alert">{{ errors.time }}</text>
      <PublishDateTime v-model:date="endDate" v-model:time="endClock" :fallback-date="date" label="结束时间" optional />
      <text v-if="errors.endTime" class="pub-error" role="alert">{{ errors.endTime }}</text>
      <view class="pub-field">
        <text>集合地点</text>
        <view class="pub-place" :class="{ 'is-invalid': errors.location }">
          <view class="pub-place-icon" aria-hidden="true"><RecruitmentIcon name="place" /></view>
          <input v-model="location" class="pub-control" maxlength="120" aria-label="集合地点" placeholder="例如：东区体育馆正门" @input="clearError('location')">
          <button v-if="location" class="pub-clear" aria-label="清空集合地点" @click="location = ''">×</button>
        </view>
        <text v-if="errors.location" class="pub-error" role="alert">{{ errors.location }}</text>
      </view>
    </PublishSection>
    <PublishSection title="人数" icon="people" tone="people" :summary="peopleSummary" :open="activeStep === 2" :done="steps[2]" @toggle="activateStep(2)">
      <PublishStepper v-model="minimumPeople" label="最少成局人数" :min="2" :max="capacity" />
      <PublishStepper v-model="capacity" label="人数上限" :min="minimumPeople" :max="100" />
      <text class="pub-muted">人数包含发起人</text>
    </PublishSection>
    <PublishSection title="招募设置" icon="sparkle" tone="recruit" :summary="recruitmentSummary" :open="activeStep === 3" :done="steps[3]" @toggle="activateStep(3)">
      <label class="pub-smart">
        <view class="pub-smart-icon" aria-hidden="true"><RecruitmentIcon name="sparkle" /></view>
        <text>智能招募</text>
        <switch :checked="smartRecruitment" color="#177556" aria-label="智能招募" @change="changeSmartRecruitment" />
      </label>
      <view class="pub-field">
        <view class="pub-field-head"><text>活动关键词</text><text class="pub-muted">{{ keywords.length }}/5</text></view>
        <view class="pub-options">
          <button v-for="keyword in selectedCategory.keywords" :key="keyword" class="pub-chip" :aria-pressed="keywords.includes(keyword)" @click="toggleKeyword(keyword)">
            <RecruitmentIcon :name="keywords.includes(keyword) ? 'check' : 'plus'" />{{ keyword }}
          </button>
        </view>
        <text v-if="errors.keywords" class="pub-error" role="alert">{{ errors.keywords }}</text>
      </view>
      <button class="pub-more" :aria-expanded="advancedOpen" @click="advancedOpen = !advancedOpen">补充设置 <RecruitmentIcon :name="advancedOpen ? 'up' : 'down'" /></button>
      <template v-if="advancedOpen">
        <view class="pub-field"><text>参与门槛</text><input v-model="threshold" class="pub-control" aria-label="参与门槛" maxlength="80"></view>
        <view class="pub-field"><text>补充说明</text><textarea v-model="content" class="pub-control pub-textarea" aria-label="补充说明" maxlength="2000" /></view>
        <PublishDateTime v-if="smartRecruitment" v-model:date="deadlineDate" v-model:time="deadlineClock" :fallback-date="date" label="智能招募截止" optional />
        <text v-if="smartRecruitment && errors.deadline" class="pub-error" role="alert">{{ errors.deadline }}</text>
      </template>
    </PublishSection>
    <template #summary>
      <view class="pub-summary" aria-label="招募摘要">
        <view class="pub-summary-head"><text class="pub-summary-title">招募摘要</text><view class="pub-audience icon-line"><RecruitmentIcon name="people" />本校同学可见</view></view>
        <view class="pub-summary-grid">
          <view class="pub-summary-detail"><view class="pub-muted icon-line"><RecruitmentIcon name="clock" />活动时间</view><text class="pub-summary-value" :class="{ 'is-missing': !time }">{{ displayTime || '待填写' }}</text></view>
          <view class="pub-summary-detail"><view class="pub-muted icon-line"><RecruitmentIcon name="place" />集合地点</view><text class="pub-summary-value" :class="{ 'is-missing': !location.trim() }">{{ location.trim() || '待填写' }}</text></view>
        </view>
        <view class="pub-invite">
          <view class="pub-seats" aria-hidden="true"><text class="pub-seat">你</text><text v-for="seat in Math.min(capacity - 1, 3)" :key="seat" class="pub-seat">+</text></view>
          <text>最多再找 {{ capacity - 1 }} 位同学</text>
        </view>
      </view>
    </template>
  </PublishComposer>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { computed, ref, watch } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import PublishComposer from '@/components/PublishComposer.vue'
import PublishDateTime from '@/components/PublishDateTime.vue'
import PublishSection from '@/components/PublishSection.vue'
import PublishStepper from '@/components/PublishStepper.vue'
import { categories, createBuddy } from '@/api/buddy'
import { ensureCampus } from './guard'

type ErrorKey = 'title' | 'time' | 'endTime' | 'location' | 'keywords' | 'deadline'

const activeStep = ref(0)
const categoryIndex = ref(0)
const projectIndex = ref(0)
const selectedCategory = computed(() => categories[categoryIndex.value])
const selectedProject = computed(() => selectedCategory.value.projects[projectIndex.value])
const title = ref('')
const content = ref('')
const location = ref('')
const threshold = ref('')
const minimumPeople = ref(2)
const capacity = ref(4)
const date = ref(new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10))
const time = ref('')
const endDate = ref('')
const endClock = ref('')
const deadlineDate = ref('')
const deadlineClock = ref('')
const smartRecruitment = ref(true)
const advancedOpen = ref(false)
const keywords = ref<string[]>([categories[0].keywords[0]])
const errors = ref<Partial<Record<ErrorKey, string>>>({})
const saving = ref(false)
const allowed = ref(false)

const dateDisplay = (value: string) => Number(value.slice(5, 7)) + ' 月 ' + Number(value.slice(8, 10)) + ' 日'
const timestamp = (value: string) => new Date(value + '+08:00').getTime()
const dateTime = (day: string, clock: string) => day && clock ? day + 'T' + clock + ':00' : ''
const startTime = computed(() => dateTime(date.value, time.value))
const endTime = computed(() => dateTime(endDate.value, endClock.value))
const matchingDeadline = computed(() => dateTime(deadlineDate.value, deadlineClock.value))
const isFuture = () => Boolean(startTime.value && timestamp(startTime.value) > Date.now())
const endValid = computed(() => !(endDate.value || endClock.value) || Boolean(endTime.value && (!startTime.value || endTime.value > startTime.value)))
const deadlineValid = () => !smartRecruitment.value || !(deadlineDate.value || deadlineClock.value)
  || Boolean(matchingDeadline.value && startTime.value && matchingDeadline.value <= startTime.value && timestamp(matchingDeadline.value) > Date.now())
const steps = computed(() => [
  Boolean(title.value.trim()),
  isFuture() && Boolean(location.value.trim()) && endValid.value,
  true,
  keywords.value.length > 0 && deadlineValid(),
])
const activitySummary = computed(() => selectedCategory.value.label + ' · ' + selectedProject.value)
const displayTime = computed(() => {
  if (!time.value) return ''
  const start = dateDisplay(date.value) + ' ' + time.value
  if (!endTime.value) return start
  return start + '–' + (endDate.value === date.value ? endClock.value : dateDisplay(endDate.value) + ' ' + endClock.value)
})
const timeLocationSummary = computed(() => {
  if (!time.value) return '待填开始时间'
  if (!location.value.trim()) return '待填集合地点'
  return endValid.value ? displayTime.value + ' · ' + location.value.trim() : '请核对结束时间'
})
const peopleSummary = computed(() => minimumPeople.value + ' 人成局 · 最多 ' + capacity.value + ' 人')
const recruitmentSummary = computed(() => (smartRecruitment.value ? '智能招募' : '常规招募')
  + (keywords.value.length ? ' · ' + keywords.value.slice(0, 2).join('、') : ' · 待选关键词'))

function safeDecode(value: unknown) {
  const text = typeof value === 'string' ? value : ''
  try { return decodeURIComponent(text) } catch { return text }
}

/** 支持从路由参数预填活动类型、标题、地点与时间 */
onLoad(options => {
  if (!options) return
  const categoryAt = categories.findIndex(item => item.value === options.category)
  if (categoryAt >= 0) {
    categoryIndex.value = categoryAt
    keywords.value = [categories[categoryAt].keywords[0]]
    const projectAt = categories[categoryAt].projects.indexOf(safeDecode(options.project))
    if (projectAt >= 0) projectIndex.value = projectAt
  }
  const presetTitle = safeDecode(options.title)
  if (presetTitle) title.value = presetTitle.slice(0, 40)
  const presetLocation = safeDecode(options.location)
  if (presetLocation) location.value = presetLocation
  const presetTime = safeDecode(options.time)
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(presetTime)) {
    date.value = presetTime.slice(0, 10)
    time.value = presetTime.slice(11, 16)
  }
})

function clearError(key: ErrorKey) { delete errors.value[key] }
watch([date, time], () => { clearError('time'); clearError('endTime'); clearError('deadline') })
watch([endDate, endClock], () => clearError('endTime'))
watch([deadlineDate, deadlineClock, smartRecruitment], () => clearError('deadline'))

function activateStep(step: number) { activeStep.value = activeStep.value === step ? -1 : step }

function changeSmartRecruitment(event: Event) {
  smartRecruitment.value = (event as Event & { detail: { value: boolean } }).detail.value
}

function changeCategory(index: number) {
  if (categoryIndex.value === index) return
  categoryIndex.value = index
  projectIndex.value = 0
  keywords.value = [categories[index].keywords[0]]
  clearError('keywords')
}

function toggleKeyword(keyword: string) {
  if (keywords.value.includes(keyword)) {
    keywords.value = keywords.value.filter(item => item !== keyword)
    if (!keywords.value.length) errors.value.keywords = '至少选择 1 个关键词'
    return
  }
  if (keywords.value.length >= 5) {
    uni.showToast({ title: '最多选择 5 个关键词', icon: 'none' })
    return
  }
  keywords.value = [...keywords.value, keyword]
  clearError('keywords')
}

onShow(async () => {
  try {
    const user = await ensureCampus()
    allowed.value = user?.identity === 'student'
    if (user && !allowed.value) {
      uni.showToast({ title: '仅在校生可发布同伴邀约', icon: 'none' })
      uni.navigateBack()
    }
  } catch (error) { console.error(error) }
})

async function submit() {
  if (saving.value || !allowed.value) return
  const nextErrors: typeof errors.value = {}
  if (!title.value.trim()) nextErrors.title = '请填写活动名称'
  if (!isFuture()) nextErrors.time = time.value ? '请选择未来的开始时间' : '请选择开始时间'
  if (!endValid.value) nextErrors.endTime = endTime.value ? '结束时间须晚于开始时间' : '请填完整结束时间'
  if (!location.value.trim()) nextErrors.location = '请填写集合地点'
  if (!keywords.value.length) nextErrors.keywords = '至少选择 1 个关键词'
  if (!deadlineValid()) nextErrors.deadline = '招募截止须在当前时间之后、活动开始之前或同时'
  errors.value = nextErrors
  const invalid = [nextErrors.title, nextErrors.time || nextErrors.endTime || nextErrors.location, undefined, nextErrors.keywords || nextErrors.deadline].findIndex(Boolean)
  if (invalid >= 0) {
    activeStep.value = invalid
    if (nextErrors.deadline) advancedOpen.value = true
    return
  }
  saving.value = true
  try {
    const post = await createBuddy({
      title: title.value.trim(), content: content.value, locationText: location.value.trim(),
      capacity: capacity.value, minimumPeople: minimumPeople.value, category: selectedCategory.value.value,
      activityProject: selectedProject.value, threshold: threshold.value.trim(), activityTime: startTime.value,
      endTime: endTime.value || undefined, smartRecruitment: smartRecruitment.value,
      matchingDeadline: smartRecruitment.value ? matchingDeadline.value || startTime.value : undefined, keywords: keywords.value,
    })
    uni.redirectTo({ url: '/pages/buddy/detail?id=' + post.id })
  } catch (error) { console.error(error) }
  finally { saving.value = false }
}
</script>
