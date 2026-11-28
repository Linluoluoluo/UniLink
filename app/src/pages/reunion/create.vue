<template>
  <view class="page ul-page create-page">
    <view><text class="ul-eyebrow">BACK TO CAMPUS</text><text class="ul-title">发起一次回校局</text><text class="ul-subtitle">写下时间和地点，把老同学和学弟学妹约到一起。</text></view>
    <view class="ul-panel form-panel">
      <view class="form-section">
        <view class="section-heading"><text class="step-number">01</text><view><text class="ul-section-title">这次回校做什么？</text><text class="ul-help">给这次返校之约起个名字</text></view></view>
        <view class="ul-field"><view class="ul-row"><text class="ul-label">标题 <text class="required">*</text></text><text class="ul-muted">{{ title.length }}/80</text></view><input v-model="title" class="ul-input" maxlength="80" placeholder="例如：毕业五周年，回母校聚聚"></view>
        <view class="ul-field"><view class="ul-row"><text class="ul-label">再补充几句</text><text class="ul-muted">选填</text></view><textarea v-model="content" class="ul-input description" maxlength="2000" placeholder="想一起逛的地方、想见的人，或者给学弟学妹的寄语…" /><text class="ul-help count-help">{{ content.length }}/2000</text></view>
      </view>
      <view class="form-section">
        <view class="section-heading"><text class="step-number">02</text><view><text class="ul-section-title">约好时间和地点</text><text class="ul-help">时间均为北京时间，活动开始前可加入或退出</text></view></view>
        <view class="ul-grid-two"><view class="ul-field"><text class="ul-label">回校日期 <text class="required">*</text></text><picker mode="date" :value="date" @change="chooseDate"><view class="ul-input"><text>{{ date }}</text><text class="field-symbol">▦</text></view></picker></view><view class="ul-field"><text class="ul-label">回校时间 <text class="required">*</text></text><picker mode="time" :value="time" @change="chooseTime"><view class="ul-input" :class="{ 'input-placeholder': !time }"><text>{{ time || '选择时间' }}</text><text class="field-symbol">◷</text></view></picker></view></view>
        <view class="ul-field"><text class="ul-label">集合地点 <text class="required">*</text></text><input v-model="location" class="ul-input" maxlength="120" placeholder="具体一点，例如：南门校名石前"></view>
      </view>
      <view class="form-section">
        <view class="section-heading"><text class="step-number">03</text><view><text class="ul-section-title">欢迎谁来？</text><text class="ul-help">回校局由校友发起，可以选择是否欢迎在校生同行</text></view></view>
        <view class="ul-grid-two"><view class="ul-field"><text class="ul-label">人数上限 <text class="required">*</text></text><input v-model="capacity" class="ul-input" type="number" placeholder="10"><text class="ul-help">2–100 人，包含你本人</text></view><view class="ul-field"><text class="ul-label">欢迎在校生</text><button class="toggle-choice allow-toggle" :class="{ 'is-active': allowStudent }" @click="allowStudent = !allowStudent"><text class="toggle-icon">{{ allowStudent ? '🎒' : '🎓' }}</text><text>{{ allowStudent ? '欢迎在校生同行' : '仅限校友参加' }}</text><text v-if="allowStudent" class="toggle-check">✓</text></button></view></view>
      </view>
    </view>
    <view class="ul-field"><text class="ul-label">结束时间（北京时间）</text><BusinessDateTime v-model="endTime" /></view><view class="publish-footer"><view><text class="summary-title">🎓 回校局 · {{ capacity || '—' }} 人 · {{ allowStudent ? '欢迎在校生' : '仅限校友' }}</text><text class="ul-help">发布后，你会自动成为本局发起人</text></view><button class="ul-primary" :disabled="saving || !allowed" @click="submit">{{ saving ? '发布中…' : '发起回校局' }} <text v-if="!saving">↗</text></button></view>
  </view>
</template>

<script setup lang="ts">
import BusinessDateTime from '@/components/BusinessDateTime.vue'
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { createReunion } from '@/api/map'
import { ensureCampus } from '@/pages/buddy/guard'
const endTime = ref('')
const title = ref(''), content = ref(''), location = ref(''), capacity = ref('10'), time = ref('')
const allowStudent = ref(true)
const date = ref(new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10))
const saving = ref(false), allowed = ref(false)
function chooseDate(e: { detail: { value: string } }) { date.value = e.detail.value }
function chooseTime(e: { detail: { value: string } }) { time.value = e.detail.value }
onShow(async () => {
  try {
    const user = await ensureCampus()
    allowed.value = user?.identity === 'alumni'
    if (user && !allowed.value) { uni.showToast({ title: '仅校友可发起回校局', icon: 'none' }); uni.navigateBack() }
  } catch (error) { console.error(error) }
})
async function submit() {
  if (saving.value || !allowed.value) return
  const count = Number(capacity.value)
  if (!title.value.trim() || !location.value.trim() || !time.value || !Number.isInteger(count) || count < 2 || count > 100) {
    uni.showToast({ title: '请填写标题、时间、地点及有效人数', icon: 'none' }); return
  }
  const activityTime = `${date.value}T${time.value}:00`
  if (new Date(`${activityTime}+08:00`).getTime() <= Date.now()) {
    uni.showToast({ title: '请选择未来的回校时间', icon: 'none' }); return
  }
  saving.value = true
  try {
    const post = await createReunion({ title: title.value.trim(), content: content.value, locationText: location.value.trim(), capacity: count, activityTime, endTime: endTime.value || undefined, allowStudent: allowStudent.value })
    uni.redirectTo({ url: `/pages/reunion/detail?id=${post.id}` })
  } catch (error) { console.error(error) }
  finally { saving.value = false }
}
</script>

<style scoped src="../map/map-ui.css"></style>
<style scoped>
.page.ul-page.create-page { max-width: 820px; }
.allow-toggle { min-height: 48px; border-radius: 11px; }
</style>
