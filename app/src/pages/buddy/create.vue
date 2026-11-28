<template>
  <view class="page ul-page create-page">
    <view class="create-intro">
      <view>
        <text class="ul-eyebrow">ACTIVITY FLOW</text>
        <text class="ul-title">沿着一条线完成计划</text>
        <text class="ul-subtitle">一次只处理一组信息，完成后自动收起。</text>
      </view>
      <view class="flow-status"><text>{{ completedCount }}/5</text><text>已完成</text></view>
    </view>

    <view class="flow-progress" aria-label="发布信息完成进度"><view :style="{ width: `${completedCount / 5 * 100}%` }" /></view>

    <view class="timeline-panel">
      <view class="timeline-item" :class="{ 'is-active': activeStep === 0, 'is-done': stepDone(0) }">
        <view class="timeline-rail"><view class="timeline-node">{{ stepDone(0) ? '✓' : '✦' }}</view><view class="timeline-line" /></view>
        <view class="timeline-content">
          <button class="timeline-heading" @click="activateStep(0)"><view><text>想做什么</text><text>{{ stepDone(0) ? activitySummary : '选择类型并给计划起名' }}</text></view><text class="heading-action">{{ activeStep === 0 ? '填写中' : stepDone(0) ? '修改' : '填写' }}</text></button>
          <view v-if="activeStep === 0" class="step-editor">
            <scroll-view class="category-scroll" scroll-x :show-scrollbar="false">
              <view class="category-strip"><button v-for="(category, index) in categories" :key="category.value" class="category-pill" :class="{ 'is-active': categoryIndex === index }" @click="changeCategory(index)"><text class="category-icon">{{ category.icon }}</text><text>{{ category.label }}</text></button></view>
            </scroll-view>
            <view class="editor-field">
              <view class="field-heading"><text class="field-label">具体项目</text><text>单选</text></view>
              <view class="option-chips"><button v-for="(project, index) in selectedCategory.projects" :key="project" class="ul-chip" :class="{ 'is-active': projectIndex === index }" @click="projectIndex = index">{{ project }}</button></view>
            </view>
            <view class="editor-field">
              <view class="field-heading"><text class="field-label">活动名称</text><text>{{ title.length }}/80</text></view>
              <view class="input-shell" :class="{ 'has-error': errors.title }"><text class="input-leading">Aa</text><input v-model="title" maxlength="80" :placeholder="selectedCategory.titleExample" @input="clearError('title')"></view>
              <text v-if="errors.title" class="field-error">{{ errors.title }}</text><text v-else class="field-help">名称具体一点，更容易让同学快速理解。</text>
            </view>
          </view>
        </view>
      </view>

      <view class="timeline-item" :class="{ 'is-active': activeStep === 1, 'is-done': stepDone(1) }">
        <view class="timeline-rail"><view class="timeline-node">{{ stepDone(1) ? '✓' : '◷' }}</view><view class="timeline-line" /></view>
        <view class="timeline-content">
          <button class="timeline-heading" @click="activateStep(1)"><view><text>什么时候</text><text>{{ stepDone(1) ? timeSummary : '选择活动开始时间' }}</text></view><text class="heading-action">{{ activeStep === 1 ? '填写中' : stepDone(1) ? '修改' : '填写' }}</text></button>
          <view v-if="activeStep === 1" class="step-editor">
            <view class="editor-note"><text>北京时间</text><text>请选择未来时间</text></view>
            <view class="time-grid">
              <picker mode="date" :value="date" @change="chooseDate"><view class="select-tile"><view class="tile-icon">日</view><view><text>活动日期</text><text>{{ dateDisplay }}</text></view><text class="tile-arrow">›</text></view></picker>
              <picker mode="time" :value="time" @change="chooseTime"><view class="select-tile" :class="{ 'has-error': errors.time }"><view class="tile-icon">时</view><view><text>开始时间</text><text :class="{ 'input-placeholder': !time }">{{ time || '请选择' }}</text></view><text class="tile-arrow">›</text></view></picker>
            </view>
            <text v-if="errors.time" class="field-error">{{ errors.time }}</text>
            <view class="optional-row"><view><text>补充结束时间</text><text>选填，方便同学安排后续时间</text></view><button :class="{ 'is-open': endTimeOpen }" @click="endTimeOpen = !endTimeOpen">{{ endTimeOpen ? '收起' : '添加' }}</button></view>
            <view v-if="endTimeOpen" class="business-time"><BusinessDateTime v-model="endTime" /></view>
          </view>
        </view>
      </view>

      <view class="timeline-item" :class="{ 'is-active': activeStep === 2, 'is-done': stepDone(2) }">
        <view class="timeline-rail"><view class="timeline-node">{{ stepDone(2) ? '✓' : '⌖' }}</view><view class="timeline-line" /></view>
        <view class="timeline-content">
          <button class="timeline-heading" @click="activateStep(2)"><view><text>在哪里</text><text>{{ location.trim() || '填写同学能直接找到的位置' }}</text></view><text class="heading-action">{{ activeStep === 2 ? '填写中' : stepDone(2) ? '修改' : '填写' }}</text></button>
          <view v-if="activeStep === 2" class="step-editor">
            <view class="input-shell" :class="{ 'has-error': errors.location }"><text class="input-leading">⌖</text><input v-model="location" maxlength="120" placeholder="例如：风雨操场 2 号场" @input="clearError('location')"><button v-if="location" class="clear-input" aria-label="清空地点" @click="location = ''">×</button></view>
            <text v-if="errors.location" class="field-error">{{ errors.location }}</text>
            <view class="location-suggestions"><text>常用校园地点</text><view><button v-for="place in campusLocations" :key="place" :class="{ 'is-active': location === place }" @click="useLocation(place)">{{ place }}</button></view></view>
            <view class="location-tip"><text>◎</text><text>鸿蒙端地图不可用时，将自动使用校园预设地点库。</text></view>
          </view>
        </view>
      </view>

      <view class="timeline-item" :class="{ 'is-active': activeStep === 3, 'is-done': stepDone(3) }">
        <view class="timeline-rail"><view class="timeline-node">{{ stepDone(3) ? '✓' : '♧' }}</view><view class="timeline-line" /></view>
        <view class="timeline-content">
          <button class="timeline-heading" @click="activateStep(3)"><view><text>找几个人</text><text>{{ peopleSummary }}</text></view><text class="heading-action">{{ activeStep === 3 ? '填写中' : stepDone(3) ? '修改' : '填写' }}</text></button>
          <view v-if="activeStep === 3" class="step-editor">
            <view class="people-controls">
              <view class="people-control" :class="{ 'has-error': errors.minimumPeople }"><view><text>最少成局</text><text>包含你本人</text></view><view class="stepper"><button aria-label="减少最少成局人数" @click="adjustMinimum(-1)">−</button><input v-model="minimumPeople" type="number" aria-label="最少成局人数" @input="clearError('minimumPeople')"><button aria-label="增加最少成局人数" @click="adjustMinimum(1)">＋</button></view></view>
              <view class="people-control" :class="{ 'has-error': errors.capacity }"><view><text>人数上限</text><text>最多 100 人</text></view><view class="stepper"><button aria-label="减少人数上限" @click="adjustCapacity(-1)">−</button><input v-model="capacity" type="number" aria-label="人数上限" @input="clearError('capacity')"><button aria-label="增加人数上限" @click="adjustCapacity(1)">＋</button></view></view>
            </view>
            <text v-if="errors.minimumPeople || errors.capacity" class="field-error">{{ errors.minimumPeople || errors.capacity }}</text>
            <view class="people-preview"><view class="avatar-stack"><text>我</text><text v-for="index in previewPartners" :key="index">＋</text></view><view><text>{{ Number(minimumPeople) || 2 }} 人即可成局</text><text>满员时共 {{ Number(capacity) || 4 }} 位伙伴</text></view></view>
          </view>
        </view>
      </view>

      <view class="timeline-item timeline-item--last" :class="{ 'is-active': activeStep === 4, 'is-done': stepDone(4) }">
        <view class="timeline-rail"><view class="timeline-node">{{ stepDone(4) ? '✓' : '⌁' }}</view></view>
        <view class="timeline-content">
          <button class="timeline-heading" @click="activateStep(4)"><view><text>怎么招募</text><text>{{ recruitmentSummary }}</text></view><text class="heading-action">{{ activeStep === 4 ? '填写中' : stepDone(4) ? '修改' : '填写' }}</text></button>
          <view v-if="activeStep === 4" class="step-editor">
            <view class="smart-card"><view class="smart-main"><view class="smart-icon">✦</view><view><text>智能招募</text><text>自动推荐给时间和兴趣相近的同校同学</text></view></view><switch :checked="smartRecruitment" color="#247258" @change="changeSmartRecruitment" /></view>
            <view class="editor-field">
              <view class="field-heading"><text class="field-label">活动关键词</text><text>{{ keywords.length }}/5</text></view>
              <view class="option-chips"><button v-for="keyword in selectedCategory.keywords" :key="keyword" class="ul-chip" :class="{ 'is-active': keywords.includes(keyword) }" @click="toggleKeyword(keyword)">{{ keyword }}</button></view>
              <text v-if="errors.keywords" class="field-error">{{ errors.keywords }}</text><text v-else class="field-help">用于同校推荐和智能匹配，至少选择 1 个。</text>
            </view>
            <button class="advanced-toggle" :class="{ 'is-open': advancedOpen }" @click="advancedOpen = !advancedOpen"><view><text>补充设置</text><text>参与门槛、详细说明与招募截止</text></view><text class="advanced-arrow">⌄</text></button>
            <view v-if="advancedOpen" class="advanced-fields">
              <view class="editor-field"><view class="field-heading"><text class="field-label">参与门槛</text><text>选填</text></view><input v-model="threshold" class="ul-input" maxlength="80" placeholder="例如：菜鸟友好、自带球拍"></view>
              <view class="editor-field"><view class="field-heading"><text class="field-label">补充说明</text><text>{{ content.length }}/2000</text></view><textarea v-model="content" class="ul-input description" maxlength="2000" placeholder="集合方式、要带的东西，或者想对搭子说的话…" /></view>
              <view v-if="smartRecruitment" class="editor-field"><view class="field-heading"><text class="field-label">智能招募截止</text><text>选填</text></view><BusinessDateTime v-model="matchingDeadline" /><text class="field-help">留空时持续招募到活动开始。</text></view>
            </view>
          </view>
        </view>
      </view>
    </view>

    <view class="publish-dock">
      <button v-if="activeStep > 0" class="back-step" aria-label="返回上一步" @click="activeStep -= 1">←</button>
      <view class="publish-summary"><text>第 {{ activeStep + 1 }} 步 · {{ stepNames[activeStep] }}</text><text>{{ activeStep < 4 ? '完成后进入下一项，内容会自动保存' : completedCount === 5 ? '核心信息完整，可以发布' : '请补全标记为必填的信息' }}</text></view>
      <button class="publish-button" :disabled="saving || !allowed" @click="primaryAction">{{ saving ? '发布中…' : activeStep < 4 ? '完成本项' : '发布搭子局' }} <text v-if="!saving">{{ activeStep < 4 ? '→' : '↗' }}</text></button>
    </view>
  </view>
</template>

<script setup lang="ts">
import BusinessDateTime from '@/components/BusinessDateTime.vue'
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { categories, createBuddy } from '@/api/buddy'
import { ensureCampus } from './guard'

type ErrorKey = 'title' | 'time' | 'location' | 'minimumPeople' | 'capacity' | 'keywords'

const stepNames = ['活动内容', '活动时间', '集合地点', '成局人数', '招募设置']
const campusLocations = ['东区体育馆', '图书馆正门', '一食堂门口', '校门口集合点']
const stepErrorKeys: ErrorKey[][] = [['title'], ['time'], ['location'], ['minimumPeople', 'capacity'], ['keywords']]
const categoryIndex = ref(0)
const projectIndex = ref(0)
const selectedCategory = computed(() => categories[categoryIndex.value])
const selectedProject = computed(() => selectedCategory.value.projects[projectIndex.value])
const threshold = ref('')
const endTime = ref('')
const matchingDeadline = ref('')
const smartRecruitment = ref(true)
const advancedOpen = ref(false)
const endTimeOpen = ref(false)
const activeStep = ref(0)
const errors = ref<Partial<Record<ErrorKey, string>>>({})
const keywords = ref<string[]>([categories[0].keywords[0]])
const title = ref(''), content = ref(''), location = ref(''), minimumPeople = ref('2'), capacity = ref('4'), time = ref('')
const date = ref(new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10))
const saving = ref(false), allowed = ref(false)

const dateDisplay = computed(() => `${Number(date.value.slice(5, 7))} 月 ${Number(date.value.slice(8, 10))} 日`)
const activitySummary = computed(() => `${selectedCategory.value.icon} ${selectedProject.value} · ${title.value.trim()}`)
const timeSummary = computed(() => `${dateDisplay.value} · ${time.value}`)
const peopleSummary = computed(() => {
  const minimum = Number(minimumPeople.value), count = Number(capacity.value)
  return Number.isInteger(minimum) && Number.isInteger(count) ? `${minimum} 人成局 · 最多 ${count} 人` : '设置成局人数'
})
const recruitmentSummary = computed(() => `${smartRecruitment.value ? '智能招募' : '常规招募'} · ${keywords.value.length ? keywords.value.slice(0, 2).join('、') : '选择关键词'}`)
const previewPartners = computed(() => Math.max(1, Math.min((Number(capacity.value) || 4) - 1, 3)))
const completedCount = computed(() => [0, 1, 2, 3, 4].filter(stepDone).length)

function activityIsFuture() {
  if (!time.value) return false
  return new Date(`${date.value}T${time.value}:00+08:00`).getTime() > Date.now()
}
function stepDone(step: number) {
  if (step === 0) return Boolean(title.value.trim())
  if (step === 1) return activityIsFuture()
  if (step === 2) return Boolean(location.value.trim())
  if (step === 3) {
    const minimum = Number(minimumPeople.value), count = Number(capacity.value)
    return Number.isInteger(minimum) && Number.isInteger(count) && minimum >= 2 && count >= minimum && count <= 100
  }
  return keywords.value.length > 0
}
function clearError(key: ErrorKey) { delete errors.value[key] }
function activateStep(step: number) { activeStep.value = step }
function chooseDate(e: { detail: { value: string } }) { date.value = e.detail.value; clearError('time') }
function chooseTime(e: { detail: { value: string } }) { time.value = e.detail.value; clearError('time') }
function changeSmartRecruitment(e: Event) { smartRecruitment.value = (e as Event & { detail: { value: boolean } }).detail.value }
function changeCategory(index: number) {
  categoryIndex.value = index
  projectIndex.value = 0
  keywords.value = [categories[index].keywords[0]]
  clearError('keywords')
}
function useLocation(place: string) { location.value = place; clearError('location') }
function adjustMinimum(delta: number) {
  const count = Math.max(2, Math.min(Number(capacity.value) || 100, (Number(minimumPeople.value) || 2) + delta))
  minimumPeople.value = String(count)
  clearError('minimumPeople')
}
function adjustCapacity(delta: number) {
  const minimum = Math.max(2, Number(minimumPeople.value) || 2)
  const count = Math.max(minimum, Math.min(100, (Number(capacity.value) || minimum) + delta))
  capacity.value = String(count)
  clearError('capacity')
}
function toggleKeyword(keyword: string) {
  if (keywords.value.includes(keyword)) {
    keywords.value = keywords.value.filter(item => item !== keyword)
    if (!keywords.value.length) errors.value.keywords = '至少选择 1 个关键词'
    return
  }
  if (keywords.value.length >= 5) { uni.showToast({ title: '最多选择 5 个关键词', icon: 'none' }); return }
  keywords.value = [...keywords.value, keyword]
  clearError('keywords')
}
function validateStep(step: number) {
  const nextErrors = { ...errors.value }
  stepErrorKeys[step].forEach(key => delete nextErrors[key])
  if (step === 0 && !title.value.trim()) nextErrors.title = '请给计划起一个容易理解的名字'
  if (step === 1) {
    if (!time.value) nextErrors.time = '请选择活动开始时间'
    else if (!activityIsFuture()) nextErrors.time = '请选择未来的活动时间'
  }
  if (step === 2 && !location.value.trim()) nextErrors.location = '请填写同学可以直接找到的集合地点'
  if (step === 3) {
    const count = Number(capacity.value), minimum = Number(minimumPeople.value)
    if (!Number.isInteger(count) || count < 2 || count > 100) nextErrors.capacity = '人数上限应为 2–100 人'
    if (!Number.isInteger(minimum) || minimum < 2 || (Number.isInteger(count) && minimum > count)) nextErrors.minimumPeople = '最少成局人数应为 2 人以上，且不能超过人数上限'
  }
  if (step === 4 && !keywords.value.length) nextErrors.keywords = '至少选择 1 个关键词'
  errors.value = nextErrors
  return !stepErrorKeys[step].some(key => Boolean(nextErrors[key]))
}
function validateAll() {
  let firstInvalid = -1
  for (let step = 0; step < stepErrorKeys.length; step += 1) {
    if (!validateStep(step) && firstInvalid < 0) firstInvalid = step
  }
  if (firstInvalid >= 0) activeStep.value = firstInvalid
  return firstInvalid < 0
}
function primaryAction() {
  if (activeStep.value < 4) {
    if (!validateStep(activeStep.value)) { uni.showToast({ title: '请先完成当前信息', icon: 'none' }); return }
    activeStep.value += 1
    return
  }
  submit()
}

onShow(async () => {
  try {
    const user = await ensureCampus(); allowed.value = user?.identity === 'student'
    if (user && !allowed.value) { uni.showToast({ title: '仅在校生可发布搭子局', icon: 'none' }); uni.navigateBack() }
  } catch (error) { console.error(error) }
})

async function submit() {
  if (saving.value || !allowed.value) return
  if (!validateAll()) { uni.showToast({ title: `还有 ${Object.keys(errors.value).length} 项需要完善`, icon: 'none' }); return }
  const count = Number(capacity.value)
  const minimum = Number(minimumPeople.value)
  const activityTime = `${date.value}T${time.value}:00`
  saving.value = true
  try {
    const post = await createBuddy({ title: title.value.trim(), content: content.value, locationText: location.value.trim(), capacity: count, minimumPeople: minimum, category: selectedCategory.value.value, activityProject: selectedProject.value, threshold: threshold.value.trim(), activityTime, endTime: endTime.value || undefined, smartRecruitment: smartRecruitment.value, matchingDeadline: smartRecruitment.value ? matchingDeadline.value || activityTime : undefined, keywords: keywords.value })
    uni.redirectTo({ url: `/pages/buddy/detail?id=${post.id}` })
  } catch (error) { console.error(error) }
  finally { saving.value = false }
}
</script>

<style scoped src="./buddy-ui.css"></style>
<style scoped>
.page.ul-page.create-page { max-width: 720px; gap: 15px; padding-bottom: 40px; --flow-green: #247258; --flow-green-soft: #e2f1e8; }
.create-intro { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; padding: 2px 2px 4px; }
.flow-status { display: flex; align-items: baseline; gap: 5px; flex-shrink: 0; padding: 8px 11px; color: var(--flow-green); background: var(--flow-green-soft); border-radius: 999px; }
.flow-status text:first-child { font-size: 15px; font-weight: 750; }.flow-status text:last-child { font-size: 9px; }
.flow-progress { width: 100%; height: 5px; overflow: hidden; background: #e4ebe6; border-radius: 999px; }
.flow-progress view { height: 100%; background: linear-gradient(90deg, var(--flow-green), #67b695); border-radius: inherit; transition: width .25s ease; }
.timeline-panel { padding: 24px 23px 26px; background: var(--ul-surface, #fff); border: 1px solid var(--ul-border, #e1e7e2); border-radius: 12px; box-shadow: 0 16px 42px rgba(35, 68, 54, .075); }
.timeline-item { display: grid; grid-template-columns: 42px minmax(0, 1fr); }
.timeline-rail { display: flex; flex-direction: column; align-items: center; }
.timeline-node { position: relative; z-index: 1; display: grid; place-items: center; width: 36px; height: 36px; color: #86948c; background: #f5f7f4; border: 1px solid #dde5df; border-radius: 50%; box-sizing: border-box; font-size: 13px; font-weight: 700; transition: background .2s, color .2s, border-color .2s; }
.timeline-line { width: 2px; min-height: 28px; flex: 1; background: #e1e7e2; }
.timeline-item.is-active .timeline-node { color: var(--flow-green); background: var(--flow-green-soft); border-color: #73b398; box-shadow: 0 0 0 5px rgba(36, 114, 88, .07); }
.timeline-item.is-done .timeline-node { color: #fff; background: var(--flow-green); border-color: var(--flow-green); box-shadow: none; }
.timeline-content { min-width: 0; padding: 0 0 18px 10px; }.timeline-item--last .timeline-content { padding-bottom: 0; }
.timeline-heading { display: flex; align-items: center; justify-content: space-between; gap: 14px; width: 100%; min-height: 42px; margin: 0; padding: 0 2px 0 0; text-align: left; color: #33493e; background: transparent; line-height: 1.4; }
.timeline-heading::after, .category-pill::after, .advanced-toggle::after, .publish-button::after, .back-step::after, .clear-input::after, .stepper button::after, .location-suggestions button::after, .optional-row button::after { border: 0; }
.timeline-heading view { min-width: 0; }.timeline-heading view text { display: block; overflow-wrap: anywhere; }
.timeline-heading view text:first-child { font-size: 14px; font-weight: 700; }.timeline-heading view text:last-child { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 10px; line-height: 1.5; }
.heading-action { flex-shrink: 0; color: var(--flow-green); font-size: 10px; }.is-active .heading-action { padding: 4px 8px; background: var(--flow-green-soft); border-radius: 999px; }
.step-editor { margin-top: 13px; padding: 18px; background: #f8faf7; border: 1px solid #e1e8e3; border-radius: 12px; animation: editor-in .18s ease-out; }
.category-scroll { width: 100%; white-space: nowrap; }.category-strip { display: inline-flex; gap: 7px; padding-bottom: 2px; }
.category-pill { display: inline-flex; align-items: center; gap: 6px; min-width: 76px; min-height: 40px; flex: 0 0 auto; margin: 0; padding: 0 12px; color: #68776f; background: #fff; border: 1px solid #dfe6e1; border-radius: 999px; font-size: 11px; line-height: 1; white-space: nowrap; }
.category-icon { font-size: 14px; }.category-pill.is-active { color: #1f664e; background: var(--flow-green-soft); border-color: #a8d2bf; font-weight: 650; }
.editor-field { margin-top: 18px; }.field-heading { display: flex; align-items: flex-end; justify-content: space-between; gap: 16px; }
.field-label { color: #32483d; font-size: 12px; font-weight: 650; }.field-heading > text:last-child { color: var(--ul-text-soft, #627168); font-size: 9px; }
.option-chips { display: flex; flex-wrap: wrap; gap: 7px; margin-top: 9px; }.option-chips .ul-chip { min-height: 36px; padding: 0 12px; border-radius: 999px; font-size: 11px; }
.input-shell { display: flex; align-items: center; gap: 10px; min-height: 52px; margin-top: 9px; padding: 0 13px; background: #fff; border: 1px solid #dfe6e1; border-radius: 11px; box-sizing: border-box; }
.input-shell input { min-width: 0; height: 50px; flex: 1; color: #263d31; font-size: 14px; }
.input-leading { display: grid; place-items: center; width: 28px; height: 28px; flex-shrink: 0; color: var(--flow-green); background: var(--flow-green-soft); border-radius: 8px; font-size: 10px; font-weight: 700; }
.clear-input { width: 32px; height: 32px; flex-shrink: 0; margin: 0; padding: 0; color: #839188; background: transparent; font-size: 17px; line-height: 32px; }
.has-error { border-color: #d85d54 !important; background: #fff8f6 !important; box-shadow: 0 0 0 3px rgba(216, 93, 84, .08); }
.field-error { display: block; margin-top: 7px; color: #c24e46; font-size: 10px; line-height: 1.5; }.field-help { display: block; margin-top: 7px; color: var(--ul-text-soft, #627168); font-size: 9px; line-height: 1.6; }
.editor-note { display: flex; align-items: center; justify-content: space-between; color: var(--ul-text-soft, #627168); font-size: 9px; }.editor-note text:first-child { color: var(--flow-green); font-weight: 650; }
.time-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; margin-top: 10px; }
.select-tile { display: grid; grid-template-columns: 34px minmax(0, 1fr) 10px; align-items: center; gap: 9px; min-height: 68px; padding: 9px 11px; color: #31473c; background: #fff; border: 1px solid #dfe6e1; border-radius: 11px; box-sizing: border-box; }
.tile-icon { display: grid; place-items: center; width: 34px; height: 34px; color: var(--flow-green); background: var(--flow-green-soft); border-radius: 9px; font-size: 10px; font-weight: 700; }
.select-tile view:nth-child(2) { min-width: 0; }.select-tile view:nth-child(2) text { display: block; overflow-wrap: anywhere; }
.select-tile view:nth-child(2) text:first-child { color: var(--ul-text-soft, #627168); font-size: 9px; }.select-tile view:nth-child(2) text:last-child { margin-top: 3px; font-size: 12px; font-weight: 650; }
.tile-arrow { color: #9ba8a1; font-size: 18px; }.input-placeholder { color: #9da9a2; }
.optional-row { display: flex; align-items: center; justify-content: space-between; gap: 14px; margin-top: 14px; padding-top: 13px; border-top: 1px solid #e0e6e2; }
.optional-row view { min-width: 0; }.optional-row view text { display: block; }.optional-row view text:first-child { color: #43594e; font-size: 11px; font-weight: 650; }.optional-row view text:last-child { margin-top: 2px; color: var(--ul-text-soft, #627168); font-size: 9px; }
.optional-row button { min-width: 52px; min-height: 34px; flex-shrink: 0; margin: 0; padding: 0 11px; color: var(--flow-green); background: var(--flow-green-soft); border-radius: 9px; font-size: 10px; }.business-time { margin-top: 11px; }
.location-suggestions { margin-top: 14px; }.location-suggestions > text { color: var(--ul-text-soft, #627168); font-size: 9px; }.location-suggestions > view { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 7px; }
.location-suggestions button { min-height: 34px; margin: 0; padding: 0 10px; color: #65746b; background: #fff; border: 1px solid #dfe6e1; border-radius: 999px; font-size: 10px; line-height: 34px; }
.location-suggestions button.is-active { color: var(--flow-green); background: var(--flow-green-soft); border-color: #a8d2bf; }
.location-tip { display: flex; align-items: flex-start; gap: 7px; margin-top: 13px; padding: 9px 10px; color: #5e776b; background: #edf6f1; border-radius: 9px; font-size: 9px; line-height: 1.55; }.location-tip text:first-child { flex-shrink: 0; color: var(--flow-green); font-weight: 700; }
.people-controls { display: grid; gap: 9px; }
.people-control { display: flex; align-items: center; justify-content: space-between; gap: 14px; min-height: 68px; padding: 10px 11px 10px 13px; background: #fff; border: 1px solid #dfe6e1; border-radius: 11px; box-sizing: border-box; }
.people-control > view:first-child { min-width: 0; }.people-control > view:first-child text { display: block; }.people-control > view:first-child text:first-child { color: #344a3f; font-size: 12px; font-weight: 650; }.people-control > view:first-child text:last-child { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 9px; }
.stepper { display: flex; align-items: center; gap: 7px; flex-shrink: 0; }.stepper button { display: grid; place-items: center; width: 34px; height: 34px; margin: 0; padding: 0; color: var(--flow-green); background: var(--flow-green-soft); border-radius: 9px; font-size: 17px; line-height: 1; }
.stepper input { width: 38px; height: 34px; padding: 0; text-align: center; color: #2b4135; background: transparent; font-size: 15px; font-weight: 700; }
.people-preview { display: flex; align-items: center; gap: 12px; margin-top: 14px; padding: 12px; background: #edf6f1; border-radius: 10px; }.avatar-stack { display: flex; padding-left: 6px; }
.avatar-stack text { display: grid; place-items: center; width: 30px; height: 30px; margin-left: -6px; color: var(--flow-green); background: #fff; border: 2px solid #edf6f1; border-radius: 50%; box-sizing: border-box; font-size: 9px; font-weight: 700; }.avatar-stack text:first-child { color: #fff; background: var(--flow-green); }
.people-preview > view:last-child text { display: block; }.people-preview > view:last-child text:first-child { color: #365146; font-size: 11px; font-weight: 650; }.people-preview > view:last-child text:last-child { margin-top: 2px; color: var(--ul-text-soft, #627168); font-size: 9px; }
.smart-card { display: flex; align-items: center; justify-content: space-between; gap: 14px; padding: 14px; background: linear-gradient(110deg, #edf6f1, #f8fbf9); border: 1px solid #cee4d8; border-radius: 11px; }
.smart-main { display: flex; align-items: center; gap: 10px; min-width: 0; }.smart-icon { display: grid; place-items: center; width: 36px; height: 36px; flex-shrink: 0; color: #fff; background: linear-gradient(145deg, var(--flow-green), #4c9b7d); border-radius: 10px; }
.smart-main view:last-child { min-width: 0; }.smart-main view:last-child text { display: block; }.smart-main view:last-child text:first-child { color: #2d473a; font-size: 12px; font-weight: 700; }.smart-main view:last-child text:last-child { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 9px; line-height: 1.5; }
.advanced-toggle { display: flex; align-items: center; justify-content: space-between; gap: 14px; width: 100%; min-height: 58px; margin: 18px 0 0; padding: 10px 13px; text-align: left; color: #455b50; background: #fff; border: 1px dashed #cfdad3; border-radius: 11px; }
.advanced-toggle view { min-width: 0; }.advanced-toggle view text { display: block; }.advanced-toggle view text:first-child { font-size: 11px; font-weight: 650; }.advanced-toggle view text:last-child { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 9px; white-space: normal; }
.advanced-arrow { flex-shrink: 0; color: #84958c; font-size: 18px; transition: transform .2s ease; }.advanced-toggle.is-open .advanced-arrow { transform: rotate(180deg); }
.advanced-fields { margin-top: 14px; padding-top: 1px; border-top: 1px solid #e0e6e2; }.description { height: 110px; min-height: 110px; margin-top: 9px; padding: 12px 14px; line-height: 1.7; }
.publish-dock { position: sticky; bottom: 10px; z-index: 12; display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 11px 12px 11px 15px; background: rgba(255,255,255,.94); border: 1px solid rgba(220,230,223,.96); border-radius: 12px; box-shadow: 0 16px 38px rgba(26, 57, 43, .16); backdrop-filter: blur(14px); }
.back-step { display: grid; place-items: center; width: 42px; height: 42px; flex-shrink: 0; margin: 0; padding: 0; color: var(--flow-green); background: var(--flow-green-soft); border-radius: 10px; font-size: 16px; line-height: 1; }
.publish-summary { min-width: 0; flex: 1; }.publish-summary text { display: block; overflow-wrap: anywhere; }.publish-summary text:first-child { color: #31473c; font-size: 11px; font-weight: 700; }.publish-summary text:last-child { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 8px; line-height: 1.45; }
.publish-button { min-width: 132px; min-height: 46px; flex-shrink: 0; margin: 0; padding: 0 16px; color: #fff; background: linear-gradient(135deg, var(--flow-green), #3f9473); border-radius: 10px; font-size: 12px; font-weight: 700; box-shadow: 0 8px 18px rgba(36, 114, 88, .2); }
.publish-button[disabled] { color: #fff; background: #cbd8d1; box-shadow: none; }
@keyframes editor-in { from { opacity: 0; transform: translateY(-4px); } to { opacity: 1; transform: translateY(0); } }
@media (max-width: 600px) {
  .page.ul-page.create-page { gap: 13px; padding-top: 16px; }
  .create-intro { align-items: flex-start; }
  .timeline-panel { padding: 19px 14px 22px; }
  .timeline-item { grid-template-columns: 38px minmax(0, 1fr); }
  .timeline-content { padding-left: 7px; }
  .step-editor { padding: 15px 12px; }
  .time-grid { grid-template-columns: minmax(0, 1fr); }
  .publish-dock { bottom: 8px; gap: 8px; padding: 9px; }
  .publish-button { min-width: 116px; padding: 0 12px; }
}
@media (max-width: 390px) {
  .flow-status { display: none; }
  .publish-summary text:last-child { display: none; }
  .people-control { align-items: flex-start; flex-direction: column; }
  .stepper { align-self: stretch; justify-content: space-between; }
}
@media (prefers-reduced-motion: reduce) {
  .flow-progress view, .advanced-arrow { transition: none; }
  .step-editor { animation: none; }
}
</style>
