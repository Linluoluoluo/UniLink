<template>
  <PublishComposer
    palette="sunset"
    page-title="发起回校局"
    action="发起回校局"
    :headline="title.trim() || '约一次回校'"
    kind="校友回校"
    mark="🎓"
    :steps="steps"
    fallback="/pages/reunion/list"
    :busy="saving"
    :disabled="!allowed"
    @publish="submit"
  >
    <PublishSection title="活动内容" icon="◇" tone="activity" :summary="title.trim() || '待填活动名称'" :open="activeStep === 0" :done="steps[0]" @toggle="toggleStep(0)">
      <view class="pub-field"><text>活动名称</text><input v-model="title" class="pub-control" maxlength="80" aria-label="活动名称" placeholder="例如：周六回校走走"></view>
      <view class="pub-field"><text>活动说明</text><textarea v-model="content" class="pub-control pub-textarea" maxlength="2000" aria-label="活动说明" /></view>
    </PublishSection>
    <PublishSection title="时间地点" icon="▦" tone="schedule" :summary="steps[1] ? time + ' · ' + location.trim() : '待填时间地点'" :missing="!steps[1]" :open="activeStep === 1" :done="steps[1]" @toggle="toggleStep(1)">
      <PublishDateTime v-model:date="date" v-model:time="time" label="开始时间" />
      <PublishDateTime v-model:date="endDate" v-model:time="endClock" :fallback-date="date" label="结束时间" optional />
      <view class="pub-field">
        <text>集合地点</text>
        <view class="pub-place">
          <text class="pub-place-icon" aria-hidden="true">⌖</text>
          <input v-model="location" class="pub-control" maxlength="120" aria-label="集合地点" placeholder="例如：南门校名石前">
          <button v-if="location" class="pub-clear" aria-label="清空集合地点" @click="location = ''">×</button>
        </view>
      </view>
    </PublishSection>
    <PublishSection title="人数与范围" icon="♧" tone="people" :summary="capacity + ' 人 · ' + (allowStudent ? '欢迎在校生' : '仅校友')" :open="activeStep === 2" :done="steps[2]" @toggle="toggleStep(2)">
      <PublishStepper v-model="capacity" label="人数上限" :min="2" :max="100" />
      <text class="pub-muted">人数包含发起人</text>
      <label class="pub-smart">
        <text class="pub-smart-icon" aria-hidden="true">♧</text><text>欢迎在校生</text>
        <switch :checked="allowStudent" color="#177556" aria-label="欢迎在校生" @change="changeAudience" />
      </label>
    </PublishSection>
    <template #summary>
      <view class="pub-summary">
        <view class="pub-summary-head"><text class="pub-summary-title">活动摘要</text><text class="pub-audience">{{ allowStudent ? '欢迎在校生' : '仅限校友' }}</text></view>
        <view class="pub-summary-grid">
          <view class="pub-summary-detail"><text class="pub-muted">◷ 开始时间</text><text class="pub-summary-value">{{ time ? date + ' ' + time : '待填写' }}</text></view>
          <view class="pub-summary-detail"><text class="pub-muted">⌖ 集合地点</text><text class="pub-summary-value">{{ location.trim() || '待填写' }}</text></view>
        </view>
        <view class="pub-invite">最多再找 {{ capacity - 1 }} 位同学</view>
      </view>
    </template>
  </PublishComposer>
</template>

<script setup lang="ts">
import PublishComposer from '@/components/PublishComposer.vue'
import PublishSection from '@/components/PublishSection.vue'
import PublishDateTime from '@/components/PublishDateTime.vue'
import PublishStepper from '@/components/PublishStepper.vue'
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { createReunion } from '@/api/map'
import { ensureCampus } from '@/pages/buddy/guard'
const activeStep = ref(0)
const endDate = ref(''), endClock = ref('')
const title = ref(''), content = ref(''), location = ref(''), capacity = ref(10), time = ref('')
const allowStudent = ref(true)
const date = ref(new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 10))
const saving = ref(false), allowed = ref(false)
const startTime = computed(() => time.value ? date.value + 'T' + time.value + ':00' : '')
const endTime = computed(() => endDate.value && endClock.value ? endDate.value + 'T' + endClock.value + ':00' : '')
const endValid = computed(() => !(endDate.value || endClock.value) || Boolean(endTime.value && endTime.value > startTime.value))
const steps = computed(() => [
  Boolean(title.value.trim()),
  Boolean(location.value.trim()) && new Date(startTime.value + '+08:00').getTime() > Date.now() && endValid.value,
  true,
])
function toggleStep(step: number) { activeStep.value = activeStep.value === step ? -1 : step }
function changeAudience(event: Event) {
  allowStudent.value = (event as Event & { detail: { value: boolean } }).detail.value
}
onShow(async () => {
  try {
    const user = await ensureCampus()
    allowed.value = user?.identity === 'alumni'
    if (user && !allowed.value) { uni.showToast({ title: '仅校友可发起回校局', icon: 'none' }); uni.navigateBack() }
  } catch (error) { console.error(error) }
})
async function submit() {
  if (saving.value || !allowed.value) return
  if (!steps.value[0]) {
    activeStep.value = 0
    uni.showToast({ title: '请填写活动名称', icon: 'none' })
    return
  }
  if (!steps.value[1]) {
    activeStep.value = 1
    const message = !location.value.trim() ? '请填写集合地点' : !endValid.value ? '请填写晚于开始时间的完整结束时间' : '请选择未来的开始时间'
    uni.showToast({ title: message, icon: 'none' })
    return
  }
  saving.value = true
  try {
    const post = await createReunion({ title: title.value.trim(), content: content.value, locationText: location.value.trim(), capacity: capacity.value, activityTime: startTime.value, endTime: endTime.value || undefined, allowStudent: allowStudent.value })
    uni.redirectTo({ url: `/pages/reunion/detail?id=${post.id}` })
  } catch (error) { console.error(error) }
  finally { saving.value = false }
}
</script>
