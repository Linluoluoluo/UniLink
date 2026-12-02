<template>
  <PublishComposer
    palette="strawberry"
    page-title="发布匹配意向"
    action="提交意向"
    :headline="project"
    :kind="category.label + ' · 智能成局'"
    :mark="category.icon"
    :steps="steps"
    fallback="/pages/buddy/list?matching=1"
    :disabled="!allowed"
    :busy="saving"
    @publish="submit"
  >
    <PublishSection title="活动内容" icon="tag" tone="activity" :summary="project" :open="activeStep === 0" :done="steps[0]" @toggle="toggleStep(0)">
      <view class="pub-field">
        <text>活动类型</text>
        <view class="pub-options">
          <button v-for="(item, index) in categories" :key="item.value" class="pub-choice" :aria-pressed="categoryIndex === index" @click="chooseCategory(index)">
            <RecruitmentIcon :name="item.icon" />{{ item.label }}
          </button>
        </view>
      </view>
      <view class="pub-field">
        <text>具体项目</text>
        <picker :range="category.projects" :value="projectIndex" @change="projectIndex = Number($event.detail.value)">
          <view class="pub-control pub-date-tile"><text>{{ project }}</text></view>
        </picker>
      </view>
    </PublishSection>
    <PublishSection title="时间安排" icon="calendar" tone="schedule" :summary="steps[1] ? startClock + ' · ' + endClock : '请核对时间'" :missing="!steps[1]" :open="activeStep === 1" :done="steps[1]" @toggle="toggleStep(1)">
      <PublishDateTime v-model:date="startDate" v-model:time="startClock" label="可开始时间" />
      <PublishDateTime v-model:date="endDate" v-model:time="endClock" label="可结束时间" />
      <PublishDateTime v-model:date="deadlineDate" v-model:time="deadlineClock" label="最晚确定时间" />
      <text v-if="submitted && timeError" class="pub-error" role="alert">{{ timeError }}</text>
    </PublishSection>
    <PublishSection title="人数" icon="people" tone="people" :summary="minimum + '–' + maximum + ' 人'" :open="activeStep === 2" :done="steps[2]" @toggle="toggleStep(2)">
      <PublishStepper v-model="minimum" label="最少人数" :min="2" :max="maximum" />
      <PublishStepper v-model="maximum" label="最多人数" :min="minimum" :max="100" />
    </PublishSection>
    <PublishSection title="匹配设置" icon="sparkle" tone="recruit" :summary="keywords.slice(0, 2).join('、') || '待选关键词'" :open="activeStep === 3" :done="steps[3]" @toggle="toggleStep(3)">
      <view class="pub-field">
        <view class="pub-field-head"><text>关键词</text><text class="pub-muted">{{ keywords.length }}/5</text></view>
        <view class="pub-options">
          <button v-for="keyword in category.keywords" :key="keyword" class="pub-chip" :aria-pressed="keywords.includes(keyword)" @click="toggleKeyword(keyword)">
            <RecruitmentIcon :name="keywords.includes(keyword) ? 'check' : 'plus'" />{{ keyword }}
          </button>
        </view>
        <text v-if="submitted && !keywords.length" class="pub-error" role="alert">至少选择 1 个关键词</text>
      </view>
      <label class="pub-smart">
        <view class="pub-smart-icon" aria-hidden="true"><RecruitmentIcon name="sparkle" /></view><text>我愿意组织</text>
        <switch :checked="organizer" color="#177556" aria-label="我愿意组织" @change="changeOrganizer" />
      </label>
    </PublishSection>
  </PublishComposer>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import PublishComposer from '@/components/PublishComposer.vue'
import PublishDateTime from '@/components/PublishDateTime.vue'
import PublishSection from '@/components/PublishSection.vue'
import PublishStepper from '@/components/PublishStepper.vue'
import { categories, createIntent } from '@/api/buddy'
import { ensureCampus } from './guard'

const activeStep = ref(0)
const categoryIndex = ref(0)
const projectIndex = ref(0)
const category = computed(() => categories[categoryIndex.value])
const project = computed(() => category.value.projects[projectIndex.value])
const keywords = ref<string[]>([categories[0].keywords[0]])
const minimum = ref(2)
const maximum = ref(4)
const organizer = ref(false)
const allowed = ref(false)
const saving = ref(false)
const submitted = ref(false)
const checkedAt = ref(Date.now())

function initialTime(hours: number) {
  const value = new Date(Date.now() + (8 + hours) * 3600000).toISOString()
  return [ref(value.slice(0, 10)), ref(value.slice(11, 16))] as const
}

const [startDate, startClock] = initialTime(24)
const [endDate, endClock] = initialTime(26)
const [deadlineDate, deadlineClock] = initialTime(12)
const dateTime = (date: string, clock: string) => date && clock ? date + 'T' + clock + ':00' : ''
const start = computed(() => dateTime(startDate.value, startClock.value))
const end = computed(() => dateTime(endDate.value, endClock.value))
const deadline = computed(() => dateTime(deadlineDate.value, deadlineClock.value))

function validateTime() {
  if (!start.value || !end.value || !deadline.value) return '请填完整的日期和时间'
  if (end.value <= start.value) return '结束时间须晚于开始时间'
  if (deadline.value > start.value || new Date(deadline.value + '+08:00').getTime() <= checkedAt.value) {
    return '最晚确定时间须在当前时间之后，且不晚于开始时间'
  }
  return ''
}

const timeError = computed(validateTime)
const steps = computed(() => [Boolean(project.value), !timeError.value, true, keywords.value.length > 0])

function toggleStep(step: number) { activeStep.value = activeStep.value === step ? -1 : step }

function chooseCategory(index: number) {
  if (categoryIndex.value === index) return
  categoryIndex.value = index
  projectIndex.value = 0
  keywords.value = [categories[index].keywords[0]]
}

function toggleKeyword(keyword: string) {
  if (keywords.value.includes(keyword)) {
    keywords.value = keywords.value.filter(item => item !== keyword)
  } else if (keywords.value.length < 5) {
    keywords.value = [...keywords.value, keyword]
  } else {
    uni.showToast({ title: '最多选择 5 个关键词', icon: 'none' })
  }
}

function changeOrganizer(event: Event) {
  organizer.value = (event as Event & { detail: { value: boolean } }).detail.value
}

onShow(async () => {
  try {
    checkedAt.value = Date.now()
    const user = await ensureCampus()
    allowed.value = user?.identity === 'student'
    if (user && !allowed.value) {
      uni.showToast({ title: '仅在校生可发布匹配意向', icon: 'none' })
      returnToMatching()
    }
  } catch (error) { console.error(error) }
})

function returnToMatching() {
  if (getCurrentPages().length > 1) uni.navigateBack()
  else uni.reLaunch({ url: '/pages/buddy/list?matching=1' })
}

async function submit() {
  if (saving.value || !allowed.value) return
  submitted.value = true
  checkedAt.value = Date.now()
  const invalidTime = validateTime()
  if (invalidTime || !keywords.value.length) {
    activeStep.value = invalidTime ? 1 : 3
    if (invalidTime) uni.showToast({ title: invalidTime, icon: 'none' })
    return
  }
  saving.value = true
  try {
    await createIntent({
      activityCategory: category.value.value, activityProject: project.value,
      timeWindows: [{ start: start.value, end: end.value }], minimumPeople: minimum.value, maximumPeople: maximum.value,
      matchingDeadline: deadline.value, organizerWillingness: organizer.value, keywords: keywords.value,
    })
    uni.showToast({ title: '意向已进入匹配', icon: 'success' })
    returnToMatching()
  } catch (error) { console.error(error) }
  finally { saving.value = false }
}
</script>
