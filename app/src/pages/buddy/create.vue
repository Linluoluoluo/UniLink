<template>
  <view class="page ul-page create-page">
    <view><text class="ul-eyebrow">MAKE A LITTLE PLAN</text><text class="ul-title">发起一个小计划</text><text class="ul-subtitle">写下时间和地点，把剩下的交给同校伙伴。</text></view>
    <view class="ul-panel form-panel">
      <view class="form-section">
        <view class="section-heading"><text class="step-number">01</text><view><text class="ul-section-title">今天想一起做什么？</text><text class="ul-help">选择一个活动类型</text></view></view>
        <view class="type-grid"><button v-for="(category, index) in categories" :key="category.value" class="type-choice" :class="{ 'is-active': categoryIndex === index }" @click="changeCategory(index)"><text class="type-icon">{{ category.icon }}</text><text>{{ category.label }}</text><text v-if="categoryIndex === index" class="type-check">✓</text></button></view>
        <view class="ul-field"><text class="ul-label">具体项目 <text class="required">*</text></text><view class="option-chips"><button v-for="(project, index) in selectedCategory.projects" :key="project" class="ul-chip" :class="{ 'is-active': projectIndex === index }" @click="projectIndex = index">{{ project }}</button></view><text class="ul-help">固定二级项目会直接进入智能匹配，不再使用“其他”兜底。</text></view>
        <view class="ul-field"><view class="ul-row"><text class="ul-label">给这个计划起个名字 <text class="required">*</text></text><text class="ul-muted">{{ title.length }}/80</text></view><input v-model="title" class="ul-input" maxlength="80" :placeholder="categories[categoryIndex].titleExample"></view>
      </view>
      <view class="form-section">
        <view class="section-heading"><text class="step-number">02</text><view><text class="ul-section-title">约好时间和地点</text><text class="ul-help">时间均为北京时间，活动开始前可加入或退出</text></view></view>
        <view class="ul-grid-two"><view class="ul-field"><text class="ul-label">活动日期 <text class="required">*</text></text><picker mode="date" :value="date" @change="chooseDate"><view class="ul-input"><text>{{ date }}</text><text class="field-symbol">▦</text></view></picker></view><view class="ul-field"><text class="ul-label">活动时间 <text class="required">*</text></text><picker mode="time" :value="time" @change="chooseTime"><view class="ul-input" :class="{ 'input-placeholder': !time }"><text>{{ time || '选择时间' }}</text><text class="field-symbol">◷</text></view></picker></view></view>
        <view class="ul-field"><text class="ul-label">集合地点 <text class="required">*</text></text><input v-model="location" class="ul-input" maxlength="120" placeholder="具体一点，例如：图书馆一楼入口"></view>
      </view>
      <view class="form-section">
        <view class="section-heading"><text class="step-number">03</text><view><text class="ul-section-title">欢迎怎样的伙伴？</text><text class="ul-help">清晰的约定，让每个人都能放心加入</text></view></view>
        <view class="ul-grid-two"><view class="ul-field"><text class="ul-label">最少成局人数 <text class="required">*</text></text><input v-model="minimumPeople" class="ul-input" type="number" placeholder="2"><text class="ul-help">达到这个人数才算成局，包含你本人</text></view><view class="ul-field"><text class="ul-label">人数上限 <text class="required">*</text></text><input v-model="capacity" class="ul-input" type="number" placeholder="4"><text class="ul-help">2–100 人，包含你本人</text></view></view>
        <view class="ul-field"><text class="ul-label">活动关键词 <text class="required">*</text></text><view class="option-chips"><button v-for="keyword in selectedCategory.keywords" :key="keyword" class="ul-chip" :class="{ 'is-active': keywords.includes(keyword) }" @click="toggleKeyword(keyword)">{{ keyword }}</button></view><text class="ul-help">选择 1–5 个；关键词用于细粒度相似度，不替代活动项目。</text></view>
        <view class="ul-field"><text class="ul-label">参与门槛</text><input v-model="threshold" class="ul-input" maxlength="80" placeholder="示例：菜鸟友好"><text class="ul-help">长尾要求仍在候选组详情和私聊中核对，不作为硬匹配条件。</text></view>
        <view class="ul-field"><view class="ul-row"><text class="ul-label">再补充几句</text><text class="ul-muted">选填</text></view><textarea v-model="content" class="ul-input description" maxlength="2000" placeholder="集合方式、需要带的东西，或者想对搭子说的话…" /><text class="ul-help count-help">{{ content.length }}/2000</text></view>
      </view>
    </view>
    <view class="ul-panel smart-panel"><view class="ul-row"><view><text class="ul-section-title">智能招募</text><text class="ul-help">帖子会和用户意向、其他帖子一起进入候选组策略。</text></view><switch :checked="smartRecruitment" color="#6373d7" @change="changeSmartRecruitment" /></view><view v-if="smartRecruitment" class="ul-field"><text class="ul-label">智能招募截止（北京时间）</text><BusinessDateTime v-model="matchingDeadline" /><text class="ul-help">留空时默认持续到活动开始；地点不会进入模型。</text></view></view>
    <view class="ul-field"><text class="ul-label">结束时间（北京时间）</text><BusinessDateTime v-model="endTime" /></view>
    <view class="publish-footer"><view><text class="summary-title">{{ categories[categoryIndex].icon }} {{ categories[categoryIndex].label }} · {{ capacity || '—' }} 人的小计划</text><text class="ul-help">发布后，你会自动成为本局发起人</text></view><button class="ul-primary" :disabled="saving || !allowed" @click="submit">{{ saving ? '发布中…' : '发布搭子局' }} <text v-if="!saving">↗</text></button></view>
  </view>
</template>

<script setup lang="ts">
import BusinessDateTime from '@/components/BusinessDateTime.vue'
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { categories, createBuddy } from '@/api/buddy'
import { ensureCampus } from './guard'
const categoryIndex = ref(0)
const projectIndex = ref(0)
const selectedCategory = computed(() => categories[categoryIndex.value])
const threshold = ref('')
const endTime = ref('')
const matchingDeadline = ref('')
const smartRecruitment = ref(true)
const keywords = ref<string[]>([categories[0].keywords[0]])
const title = ref(''), content = ref(''), location = ref(''), minimumPeople = ref('2'), capacity = ref('4'), time = ref('')
const date = ref(new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10))
const saving = ref(false), allowed = ref(false)
function chooseDate(e: { detail: { value: string } }) { date.value = e.detail.value }
function chooseTime(e: { detail: { value: string } }) { time.value = e.detail.value }
function changeSmartRecruitment(e: Event) { smartRecruitment.value = (e as Event & { detail: { value: boolean } }).detail.value }
function changeCategory(index: number) { categoryIndex.value = index; projectIndex.value = 0; keywords.value = [categories[index].keywords[0]] }
function toggleKeyword(keyword: string) {
  if (keywords.value.includes(keyword)) { keywords.value = keywords.value.filter(item => item !== keyword); return }
  if (keywords.value.length >= 5) { uni.showToast({ title: '最多选择 5 个关键词', icon: 'none' }); return }
  keywords.value = [...keywords.value, keyword]
}
onShow(async () => {
  try {
    const user = await ensureCampus(); allowed.value = user?.identity === 'student'
    if (user && !allowed.value) { uni.showToast({ title: '仅在校生可发布搭子局', icon: 'none' }); uni.navigateBack() }
  } catch (error) { console.error(error) }
})
async function submit() {
  if (saving.value || !allowed.value) return
  const count = Number(capacity.value)
  const minimum = Number(minimumPeople.value)
  if (!title.value.trim() || !location.value.trim() || !time.value || !Number.isInteger(count) || count < 2 || count > 100 || !Number.isInteger(minimum) || minimum < 2 || minimum > count || !keywords.value.length) {
    uni.showToast({ title: '请填写标题、时间、地点、人数并选择关键词', icon: 'none' }); return
  }
  const activityTime = `${date.value}T${time.value}:00`
  if (new Date(`${activityTime}+08:00`).getTime() <= Date.now()) {
    uni.showToast({ title: '请选择未来的活动时间', icon: 'none' }); return
  }
  saving.value = true
  try {
    const post = await createBuddy({ title: title.value.trim(), content: content.value, locationText: location.value.trim(), capacity: count, minimumPeople: minimum, category: selectedCategory.value.value, activityProject: selectedCategory.value.projects[projectIndex.value], threshold: threshold.value.trim(), activityTime, endTime: endTime.value || undefined, smartRecruitment: smartRecruitment.value, matchingDeadline: smartRecruitment.value ? matchingDeadline.value || activityTime : undefined, keywords: keywords.value })
    uni.redirectTo({ url: `/pages/buddy/detail?id=${post.id}` })
  } catch (error) { console.error(error) }
  finally { saving.value = false }
}
</script>

<style scoped src="./buddy-ui.css"></style>
<style scoped>
.page.ul-page.create-page { max-width: 820px; }.form-panel { padding: 30px 34px; }
.form-section { display: flex; flex-direction: column; gap: 22px; }.form-section + .form-section { margin-top: 30px; padding-top: 30px; border-top: 1px solid #edf0f6; }
.section-heading { display: flex; align-items: center; gap: 13px; }.section-heading .ul-help { margin-top: 3px; }.step-number { display: flex; align-items: center; justify-content: center; width: 35px; height: 35px; flex-shrink: 0; border-radius: 11px; background: #eef0ff; color: #6373d7; font-size: 12px; font-weight: 700; }
.type-grid { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 10px; }.type-choice { position: relative; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 9px; min-height: 91px; width: 100%; margin: 0; padding: 14px 4px; border: 1px solid #e9edf4; border-radius: 13px; background: #fcfcfe; color: #78839a; font-size: 12px; line-height: 1.4; }.type-choice::after { border: none; }.type-choice.is-active { background: #eff1ff; border-color: #9eabf8; color: #5163d3; font-weight: 600; }.type-icon { font-size: 26px; }.type-check { position: absolute; top: 7px; right: 8px; font-size: 10px; }.type-choice:focus-visible { outline: 3px solid #b6c1ff; outline-offset: 2px; }
.option-chips { display: flex; flex-wrap: wrap; gap: 8px; }.smart-panel { display: flex; flex-direction: column; gap: 18px; padding: 23px 27px; }.smart-panel .ul-help { display: block; margin-top: 5px; }
.required { color: #8291de; }.field-symbol { color: #97a3bc; font-size: 18px; }.input-placeholder { color: #a0a9ba; }.ul-field .ul-row { align-items: baseline; }.ul-field .ul-row .ul-muted { font-size: 10px; }.description { height: 128px; min-height: 128px; padding: 13px 15px; line-height: 1.8; }.count-help { text-align: right; }
.publish-footer { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding: 0 5px; }.summary-title { color: #6c7790; font-size: 13px; }.publish-footer .ul-help { font-size: 11px; }.publish-footer .ul-primary { min-width: 164px; flex-shrink: 0; }
@media (max-width: 600px) { .form-panel { padding: 22px 19px; }.type-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 6px; }.type-choice { min-height: 77px; font-size: 11px; padding: 12px 2px; }.type-icon { font-size: 23px; }.form-section { gap: 19px; }.section-heading .ul-help { font-size: 10px; }.ul-section-title { font-size: 16px; }.publish-footer { flex-direction: column; align-items: stretch; gap: 14px; padding: 0; }.publish-footer .ul-primary { width: 100%; }.publish-footer > view { text-align: center; } }
@media (max-width: 360px) { .ul-grid-two { grid-template-columns: minmax(0, 1fr); }.type-choice { min-width: 0; }.section-heading .ul-help { line-height: 1.7; } }
</style>
