<template>
  <view class="page ul-page create-page">
    <view class="create-intro">
      <text class="ul-eyebrow">QUICK CREATE</text>
      <text class="ul-title">发起一个搭子局</text>
      <text class="ul-subtitle">先把时间地点约清楚，其他设置按需展开。</text>
    </view>

    <view class="event-poster" :class="`poster-${selectedCategory.value}`">
      <view class="poster-orb poster-orb--one" />
      <view class="poster-orb poster-orb--two" />
      <view class="poster-top">
        <text>UNILINK · CAMPUS PLAN</text>
        <text class="poster-school">同校认证</text>
      </view>
      <view class="poster-main">
        <text class="poster-category">{{ selectedCategory.icon }} {{ selectedCategory.label }} · {{ selectedProject }}</text>
        <text class="poster-title" :class="{ 'poster-title--placeholder': !title.trim() }">{{ posterTitle }}</text>
      </view>
      <view class="poster-meta">
        <text>◷ {{ posterTime }}</text>
        <text>⌖ {{ location.trim() || '集合地点待补充' }}</text>
        <text>♧ {{ minimumPeople || '—' }}–{{ capacity || '—' }} 人</text>
      </view>
    </view>

    <view class="quick-panel">
      <view class="panel-heading">
        <view><text class="ul-section-title">30 秒完成核心信息</text><text class="ul-help">发布所需的内容都在这里</text></view>
        <text class="completion-badge">{{ readinessText }}</text>
      </view>

      <scroll-view class="category-scroll" scroll-x :show-scrollbar="false">
        <view class="category-strip">
          <button v-for="(category, index) in categories" :key="category.value" class="category-pill" :class="{ 'is-active': categoryIndex === index }" @click="changeCategory(index)">
            <text>{{ category.icon }}</text><text>{{ category.label }}</text>
          </button>
        </view>
      </scroll-view>

      <view class="quick-field">
        <text class="quick-label">具体项目</text>
        <view class="option-chips"><button v-for="(project, index) in selectedCategory.projects" :key="project" class="ul-chip" :class="{ 'is-active': projectIndex === index }" @click="projectIndex = index">{{ project }}</button></view>
      </view>

      <view class="quick-field">
        <view class="field-heading"><text class="quick-label">活动名称</text><text>{{ title.length }}/80</text></view>
        <input v-model="title" class="ul-input hero-input" :class="{ 'has-error': errors.title }" maxlength="80" :placeholder="selectedCategory.titleExample" @input="clearError('title')">
        <text v-if="errors.title" class="field-error">{{ errors.title }}</text>
      </view>

      <view class="detail-list">
        <view class="detail-block">
          <view class="detail-title"><text class="detail-symbol">◷</text><view><text>什么时候</text><text>时间均为北京时间</text></view></view>
          <view class="time-grid">
            <picker mode="date" :value="date" @change="chooseDate"><view class="compact-input"><text class="compact-label">日期</text><text>{{ dateDisplay }}</text></view></picker>
            <picker mode="time" :value="time" @change="chooseTime"><view class="compact-input" :class="{ 'has-error': errors.time }"><text class="compact-label">开始时间</text><text :class="{ 'input-placeholder': !time }">{{ time || '请选择' }}</text></view></picker>
          </view>
          <text v-if="errors.time" class="field-error">{{ errors.time }}</text>
        </view>

        <view class="detail-block">
          <view class="detail-title"><text class="detail-symbol">⌖</text><view><text>在哪里集合</text><text>写到同学可以直接找到的位置</text></view></view>
          <input v-model="location" class="ul-input" :class="{ 'has-error': errors.location }" maxlength="120" placeholder="例如：风雨操场 2 号场" @input="clearError('location')">
          <text v-if="errors.location" class="field-error">{{ errors.location }}</text>
        </view>

        <view class="detail-block">
          <view class="detail-title"><text class="detail-symbol">♧</text><view><text>多少人成局</text><text>人数都包含你本人</text></view></view>
          <view class="people-grid">
            <view><text class="compact-label">最少成局</text><input v-model="minimumPeople" class="ul-input number-input" :class="{ 'has-error': errors.minimumPeople }" type="number" placeholder="2" @input="clearError('minimumPeople')"></view>
            <view><text class="compact-label">人数上限</text><input v-model="capacity" class="ul-input number-input" :class="{ 'has-error': errors.capacity }" type="number" placeholder="4" @input="clearError('capacity')"></view>
          </view>
          <text v-if="errors.minimumPeople || errors.capacity" class="field-error">{{ errors.minimumPeople || errors.capacity }}</text>
        </view>
      </view>
    </view>

    <view class="smart-card">
      <view class="smart-main"><view class="smart-icon">✦</view><view><text class="ul-section-title">智能招募</text><text class="ul-help">自动推荐给时间和兴趣相近的同校同学</text></view></view>
      <switch :checked="smartRecruitment" color="#e86c62" @change="changeSmartRecruitment" />
    </view>

    <button class="advanced-toggle" :class="{ 'is-open': advancedOpen }" @click="advancedOpen = !advancedOpen">
      <view><text>更多设置</text><text>结束时间、关键词、参与门槛与补充说明</text></view><text class="advanced-arrow">⌄</text>
    </button>

    <view v-if="advancedOpen" class="advanced-panel">
      <view class="quick-field">
        <view class="field-heading"><text class="quick-label">结束时间</text><text>选填</text></view>
        <BusinessDateTime v-model="endTime" />
      </view>

      <view class="quick-field">
        <view class="field-heading"><text class="quick-label">活动关键词</text><text>选择 1–5 个</text></view>
        <view class="option-chips"><button v-for="keyword in selectedCategory.keywords" :key="keyword" class="ul-chip" :class="{ 'is-active': keywords.includes(keyword) }" @click="toggleKeyword(keyword)">{{ keyword }}</button></view>
        <text v-if="errors.keywords" class="field-error">{{ errors.keywords }}</text>
      </view>

      <view class="quick-field">
        <view class="field-heading"><text class="quick-label">参与门槛</text><text>选填</text></view>
        <input v-model="threshold" class="ul-input" maxlength="80" placeholder="例如：菜鸟友好、自带球拍">
        <text class="ul-help">用于提前说明要求，不作为系统硬性筛选条件。</text>
      </view>

      <view class="quick-field">
        <view class="field-heading"><text class="quick-label">补充说明</text><text>{{ content.length }}/2000</text></view>
        <textarea v-model="content" class="ul-input description" maxlength="2000" placeholder="集合方式、要带的东西，或者想对搭子说的话…" />
      </view>

      <view v-if="smartRecruitment" class="quick-field deadline-field">
        <view class="field-heading"><text class="quick-label">智能招募截止</text><text>选填</text></view>
        <BusinessDateTime v-model="matchingDeadline" />
        <text class="ul-help">留空时持续招募到活动开始。</text>
      </view>
    </view>

    <view class="publish-dock">
      <view class="publish-summary"><text>{{ selectedCategory.icon }} {{ selectedProject }} · {{ capacity || '—' }} 人</text><text>{{ publishSummary }}</text></view>
      <button class="publish-button" :disabled="saving || !allowed" @click="submit">{{ saving ? '发布中…' : '发布搭子局' }} <text v-if="!saving">↗</text></button>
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

const categoryIndex = ref(0)
const projectIndex = ref(0)
const selectedCategory = computed(() => categories[categoryIndex.value])
const selectedProject = computed(() => selectedCategory.value.projects[projectIndex.value])
const threshold = ref('')
const endTime = ref('')
const matchingDeadline = ref('')
const smartRecruitment = ref(true)
const advancedOpen = ref(false)
const errors = ref<Partial<Record<ErrorKey, string>>>({})
const keywords = ref<string[]>([categories[0].keywords[0]])
const title = ref(''), content = ref(''), location = ref(''), minimumPeople = ref('2'), capacity = ref('4'), time = ref('')
const date = ref(new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10))
const saving = ref(false), allowed = ref(false)

const posterTitle = computed(() => title.value.trim() || selectedCategory.value.titleExample.replace(/^例如：/, ''))
const dateDisplay = computed(() => `${Number(date.value.slice(5, 7))} 月 ${Number(date.value.slice(8, 10))} 日`)
const posterTime = computed(() => `${dateDisplay.value}${time.value ? ` · ${time.value}` : ' · 时间待定'}`)
const missingItems = computed(() => {
  const items: string[] = []
  if (!title.value.trim()) items.push('活动名称')
  if (!time.value) items.push('开始时间')
  if (!location.value.trim()) items.push('集合地点')
  const minimum = Number(minimumPeople.value), count = Number(capacity.value)
  if (!Number.isInteger(minimum) || !Number.isInteger(count) || minimum < 2 || count < minimum || count > 100) items.push('成局人数')
  if (!keywords.value.length) items.push('活动关键词')
  return items
})
const readinessText = computed(() => missingItems.value.length ? `还差 ${missingItems.value.length} 项` : '可以发布')
const publishSummary = computed(() => missingItems.value.length ? `还需填写${missingItems.value.slice(0, 2).join('、')}` : '信息完整，发布后你将成为发起人')

function clearError(key: ErrorKey) { delete errors.value[key] }
function chooseDate(e: { detail: { value: string } }) { date.value = e.detail.value; clearError('time') }
function chooseTime(e: { detail: { value: string } }) { time.value = e.detail.value; clearError('time') }
function changeSmartRecruitment(e: Event) { smartRecruitment.value = (e as Event & { detail: { value: boolean } }).detail.value }
function changeCategory(index: number) {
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
  if (keywords.value.length >= 5) { uni.showToast({ title: '最多选择 5 个关键词', icon: 'none' }); return }
  keywords.value = [...keywords.value, keyword]
  clearError('keywords')
}
function validate() {
  const nextErrors: Partial<Record<ErrorKey, string>> = {}
  const count = Number(capacity.value)
  const minimum = Number(minimumPeople.value)
  if (!title.value.trim()) nextErrors.title = '请给计划起一个容易理解的名字'
  if (!time.value) nextErrors.time = '请选择活动开始时间'
  if (!location.value.trim()) nextErrors.location = '请填写同学可以直接找到的集合地点'
  if (!Number.isInteger(count) || count < 2 || count > 100) nextErrors.capacity = '人数上限应为 2–100 人'
  if (!Number.isInteger(minimum) || minimum < 2 || (Number.isInteger(count) && minimum > count)) nextErrors.minimumPeople = '最少成局人数应为 2 人以上，且不能超过人数上限'
  if (!keywords.value.length) nextErrors.keywords = '至少选择 1 个关键词'
  if (time.value) {
    const activityTime = `${date.value}T${time.value}:00`
    if (new Date(`${activityTime}+08:00`).getTime() <= Date.now()) nextErrors.time = '请选择未来的活动时间'
  }
  errors.value = nextErrors
  if (nextErrors.keywords) advancedOpen.value = true
  return Object.keys(nextErrors).length === 0
}

onShow(async () => {
  try {
    const user = await ensureCampus(); allowed.value = user?.identity === 'student'
    if (user && !allowed.value) { uni.showToast({ title: '仅在校生可发布搭子局', icon: 'none' }); uni.navigateBack() }
  } catch (error) { console.error(error) }
})

async function submit() {
  if (saving.value || !allowed.value) return
  if (!validate()) {
    uni.showToast({ title: `还有 ${Object.keys(errors.value).length} 项需要完善`, icon: 'none' })
    return
  }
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
.page.ul-page.create-page { max-width: 760px; gap: 16px; padding-bottom: 36px; --create-coral: #e86c62; --create-coral-soft: #ffebe7; }
.create-intro { padding: 2px 2px 4px; }
.event-poster { position: relative; display: flex; flex-direction: column; justify-content: space-between; min-height: 290px; padding: 25px 27px; overflow: hidden; color: #fff; border-radius: 12px; background: linear-gradient(145deg, #e97059, #d75472 54%, #7453a7); box-shadow: 0 20px 48px rgba(137, 63, 84, .2); }
.poster-meal { background: linear-gradient(145deg, #ef8a4f, #df6458 54%, #a84f71); }
.poster-sport { background: linear-gradient(145deg, #e97059, #d75472 54%, #7453a7); }
.poster-study { background: linear-gradient(145deg, #4d83d1, #6670bd 56%, #73569d); }
.poster-carpool { background: linear-gradient(145deg, #247258, #2e7b78 56%, #3d6f9a); }
.poster-leisure { background: linear-gradient(145deg, #7f54ad, #b85693 52%, #da626f); }
.poster-campus { background: linear-gradient(145deg, #327896, #317869 55%, #506d9a); }
.poster-orb { position: absolute; border-radius: 50%; background: rgba(255,255,255,.1); pointer-events: none; }
.poster-orb--one { top: -72px; right: -54px; width: 220px; height: 220px; }
.poster-orb--two { right: 100px; bottom: -100px; width: 170px; height: 170px; background: rgba(255,255,255,.065); }
.poster-top, .poster-meta { position: relative; z-index: 1; display: flex; align-items: center; flex-wrap: wrap; gap: 8px; }
.poster-top { justify-content: space-between; font-size: 10px; font-weight: 700; letter-spacing: 1.5px; }
.poster-school { padding: 5px 9px; background: rgba(255,255,255,.14); border-radius: 999px; letter-spacing: 0; }
.poster-main { position: relative; z-index: 1; margin: 32px 0 26px; }
.poster-category { display: inline-flex; padding: 6px 10px; background: rgba(255,255,255,.16); border-radius: 999px; font-size: 11px; }
.poster-title { display: block; max-width: 560px; margin-top: 13px; font-size: 34px; font-weight: 750; line-height: 1.22; letter-spacing: -.8px; overflow-wrap: anywhere; }
.poster-title--placeholder { opacity: .76; }
.poster-meta text { max-width: 100%; padding: 6px 10px; background: rgba(255,255,255,.13); border-radius: 999px; font-size: 11px; overflow-wrap: anywhere; }
.quick-panel, .advanced-panel { padding: 24px; background: var(--ul-surface, #fff); border: 1px solid var(--ul-border, #e1e7e2); border-radius: 12px; box-shadow: 0 12px 34px rgba(35, 68, 54, .055); }
.panel-heading, .field-heading { display: flex; align-items: flex-end; justify-content: space-between; gap: 16px; }
.completion-badge { flex-shrink: 0; padding: 5px 9px; color: var(--ul-primary, #247258); background: var(--ul-primary-soft, #dcefe4); border-radius: 999px; font-size: 10px; }
.category-scroll { width: 100%; margin-top: 20px; white-space: nowrap; }
.category-strip { display: inline-flex; gap: 8px; padding-bottom: 2px; }
.category-pill { display: inline-flex; align-items: center; gap: 6px; min-width: 82px; min-height: 42px; flex: 0 0 auto; margin: 0; padding: 0 14px; color: #697970; background: #f7f9f6; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 999px; font-size: 12px; line-height: 1; white-space: nowrap; }
.category-pill::after, .advanced-toggle::after, .publish-button::after { border: 0; }
.category-pill.is-active { color: #b85348; background: var(--create-coral-soft); border-color: #efb8ae; font-weight: 650; }
.quick-field { margin-top: 21px; }
.quick-label { color: #32483d; font-size: 13px; font-weight: 650; }
.field-heading > text:last-child { color: var(--ul-text-soft, #627168); font-size: 10px; }
.option-chips { display: flex; flex-wrap: wrap; gap: 7px; margin-top: 9px; }
.hero-input { height: 54px; margin-top: 9px; font-size: 16px; font-weight: 600; }
.detail-list { margin-top: 22px; border-top: 1px solid var(--ul-border, #e1e7e2); }
.detail-block { padding: 19px 0; border-bottom: 1px solid var(--ul-border, #e1e7e2); }
.detail-block:last-child { padding-bottom: 0; border-bottom: 0; }
.detail-title { display: flex; align-items: center; gap: 11px; margin-bottom: 13px; }
.detail-symbol { display: grid; place-items: center; width: 35px; height: 35px; flex-shrink: 0; color: #b85348; background: var(--create-coral-soft); border-radius: 11px; font-size: 16px; }
.detail-title view { min-width: 0; }
.detail-title view text { display: block; }
.detail-title view text:first-child { color: #30463a; font-size: 13px; font-weight: 650; }
.detail-title view text:last-child { margin-top: 2px; color: var(--ul-text-soft, #627168); font-size: 10px; }
.time-grid, .people-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.compact-input { display: flex; flex-direction: column; justify-content: center; min-height: 58px; padding: 8px 13px; color: #263d31; background: #fbfcfa; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 11px; font-size: 14px; }
.compact-label { display: block; margin-bottom: 4px; color: var(--ul-text-soft, #627168); font-size: 9px; }
.number-input { font-size: 16px; font-weight: 650; }
.has-error { border-color: #d85d54 !important; background: #fff8f6 !important; box-shadow: 0 0 0 3px rgba(216, 93, 84, .08); }
.field-error { display: block; margin-top: 7px; color: #c24e46; font-size: 10px; line-height: 1.5; }
.input-placeholder { color: #9da9a2; }
.smart-card { display: flex; align-items: center; justify-content: space-between; gap: 18px; padding: 18px 20px; background: linear-gradient(110deg, #fff8ed, #fffdf8); border: 1px solid #efdfc2; border-radius: 12px; }
.smart-main { display: flex; align-items: center; gap: 12px; min-width: 0; }
.smart-icon { display: grid; place-items: center; width: 39px; height: 39px; flex-shrink: 0; color: #fff; background: linear-gradient(145deg, var(--create-coral), #d45279); border-radius: 12px; }
.smart-main .ul-help { margin-top: 3px; }
.advanced-toggle { display: flex; align-items: center; justify-content: space-between; gap: 16px; width: 100%; min-height: 68px; margin: 0; padding: 12px 17px; text-align: left; color: #455b50; background: transparent; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 12px; }
.advanced-toggle view { min-width: 0; }
.advanced-toggle view text { display: block; }
.advanced-toggle view text:first-child { font-size: 13px; font-weight: 650; }
.advanced-toggle view text:last-child { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 10px; white-space: normal; }
.advanced-arrow { flex-shrink: 0; color: #84958c; font-size: 20px; transition: transform .2s ease; }
.advanced-toggle.is-open .advanced-arrow { transform: rotate(180deg); }
.advanced-panel { padding-top: 4px; }
.advanced-panel .quick-field { padding-top: 20px; }
.advanced-panel .quick-field + .quick-field { border-top: 1px solid var(--ul-border, #e1e7e2); }
.description { height: 118px; min-height: 118px; margin-top: 9px; padding: 12px 14px; line-height: 1.75; }
.deadline-field { padding-bottom: 20px; }
.publish-dock { position: sticky; bottom: 12px; z-index: 12; display: flex; align-items: center; justify-content: space-between; gap: 17px; padding: 13px 14px 13px 17px; background: rgba(255,255,255,.92); border: 1px solid rgba(220,230,223,.94); border-radius: 12px; box-shadow: 0 16px 38px rgba(26, 57, 43, .15); backdrop-filter: blur(14px); }
.publish-summary { min-width: 0; }
.publish-summary text { display: block; overflow-wrap: anywhere; }
.publish-summary text:first-child { color: #31473c; font-size: 12px; font-weight: 700; }
.publish-summary text:last-child { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 9px; }
.publish-button { min-width: 154px; min-height: 48px; flex-shrink: 0; margin: 0; padding: 0 18px; color: #fff; background: linear-gradient(135deg, var(--create-coral), #d75374); border-radius: 10px; font-size: 13px; font-weight: 700; box-shadow: 0 8px 18px rgba(214, 83, 103, .2); }
.publish-button[disabled] { color: #fff; background: #d7c7c4; box-shadow: none; }
@media (max-width: 600px) {
  .page.ul-page.create-page { gap: 13px; padding-top: 16px; }
  .event-poster { min-height: 252px; padding: 21px 19px; }
  .poster-main { margin: 27px 0 22px; }
  .poster-title { font-size: 28px; }
  .poster-meta { gap: 6px; }
  .poster-meta text { font-size: 10px; }
  .quick-panel, .advanced-panel { padding: 20px 17px; }
  .panel-heading { align-items: flex-start; }
  .category-scroll { margin-top: 17px; }
  .smart-card { padding: 16px; }
  .publish-dock { bottom: 8px; gap: 10px; padding: 11px; }
  .publish-button { min-width: 132px; }
}
@media (max-width: 360px) {
  .time-grid, .people-grid { grid-template-columns: minmax(0, 1fr); }
  .publish-dock { align-items: stretch; flex-direction: column; }
  .publish-button { width: 100%; }
}
@media (prefers-reduced-motion: reduce) { .advanced-arrow { transition: none; } }
</style>
