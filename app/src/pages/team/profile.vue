<template>
  <PublishComposer
    palette="citrus"
    page-title="我的技能卡"
    action="保存技能卡"
    headline="技能与组队偏好"
    kind="科研竞赛"
    mark="team"
    :steps="steps"
    fallback="/pages/profile/index"
    :busy="saving"
    busy-label="保存中…"
    :disabled="!steps[0] || !targetEvent.trim()"
    @publish="save"
  >
    <PublishSection title="技能标签" icon="tag" tone="activity" :summary="'已选 ' + selectedTags.length + '/10'" :open="activeStep === 0" :done="steps[0]" @toggle="toggleStep(0)">
      <CompactChoicePicker label="选择技能" :summary="selectedTags.length + ' / 10'" :options="tagOptions" :selected="selectedTags" multiple @choose="toggleTag" />
      <view v-if="selectedTags.length" class="pub-options" aria-label="已选技能">
        <button v-for="tag in selectedTags" :key="tag" class="pub-chip" aria-pressed="true" :aria-label="'移除技能 ' + tag" @click="toggleTag(tag)">{{ tag }} <text aria-hidden="true">×</text></button>
      </view>
      <view class="pub-inline">
        <input v-model="newTag" class="pub-control" maxlength="16" aria-label="新建技能标签" placeholder="新增技能标签" @confirm="addTag">
        <button class="pub-action" :disabled="creatingTag || !newTag.trim()" @click="addTag">新建</button>
      </view>
    </PublishSection>
    <PublishSection title="投入与目标" icon="clock" tone="schedule" :summary="targetEvent.trim() || '待填目标赛事或科研方向'" :open="activeStep === 1" :done="steps[1]" @toggle="toggleStep(1)">
      <PublishStepper v-model="weeklyHours" label="每周可投入（小时）" :min="0" :max="80" />
      <view class="pub-field">
        <text>目标赛事 / 科研方向</text>
        <input v-model="targetEvent" class="pub-control" maxlength="40" aria-label="目标赛事或科研方向" placeholder="例如：数学建模竞赛、导师科研课题">
        <CompactChoicePicker v-if="eventOptions.length" label="已收录赛事与科研方向" :summary="eventOptions.some(item => item.value === targetEvent) ? targetEvent : '查看列表'" :options="eventOptions" :selected="[targetEvent]" @choose="targetEvent = $event" />
      </view>
    </PublishSection>
  </PublishComposer>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import CompactChoicePicker from '@/components/CompactChoicePicker.vue'
import PublishComposer from '@/components/PublishComposer.vue'
import PublishSection from '@/components/PublishSection.vue'
import PublishStepper from '@/components/PublishStepper.vue'
import {
  createSkillTag, getMyTeamProfile, listCompetitions,
  listSkillTags, saveMyTeamProfile, type Competition, type SkillTag,
} from '@/api/team'
import { ensureCampus } from '../buddy/guard'

const activeStep = ref(0)
const tags = ref<SkillTag[]>([])
const competitions = ref<Competition[]>([])
const selectedTags = ref<string[]>([])
const newTag = ref('')
const weeklyHours = ref(10)
const targetEvent = ref('')
const creatingTag = ref(false)
const saving = ref(false)

const eventOptions = computed(() => [...new Map(competitions.value.map(competition => [competition.name, competition])).values()]
  .map(competition => ({ value: competition.name, label: (competition.category === 'research' ? '科研 · ' : '竞赛 · ') + competition.name })))
const tagOptions = computed(() => [...new Set([...tags.value.map(tag => tag.name), ...selectedTags.value])].map(value => ({ value, label: value })))
const steps = computed(() => [
  selectedTags.value.length > 0,
  Boolean(targetEvent.value.trim()) && Number.isInteger(weeklyHours.value) && weeklyHours.value >= 0 && weeklyHours.value <= 80,
])

function toggleStep(step: number) { activeStep.value = activeStep.value === step ? -1 : step }

function toggleTag(name: string) {
  selectedTags.value = selectedTags.value.includes(name)
    ? selectedTags.value.filter(item => item !== name)
    : selectedTags.value.length >= 10 ? selectedTags.value : [...selectedTags.value, name]
}

async function addTag() {
  const text = newTag.value.trim()
  if (!text || creatingTag.value) return
  creatingTag.value = true
  try {
    const created = await createSkillTag(text)
    tags.value = [...tags.value, created]
    if (selectedTags.value.length < 10 && !selectedTags.value.includes(created.name)) selectedTags.value = [...selectedTags.value, created.name]
    newTag.value = ''
  } catch (error) { console.error(error) } finally { creatingTag.value = false }
}

async function save() {
  if (saving.value || !selectedTags.value.length || !targetEvent.value.trim()) return
  const hours = Number(weeklyHours.value)
  if (!Number.isInteger(hours) || hours < 0 || hours > 80) {
    activeStep.value = 1
    uni.showToast({ title: '每周时长需为 0 到 80 的整数', icon: 'none' })
    return
  }
  saving.value = true
  try {
    await saveMyTeamProfile({ skillTags: selectedTags.value, weeklyHours: hours, targetEvent: targetEvent.value.trim() })
    uni.showToast({ title: '技能卡已保存', icon: 'none' })
  } catch (error) { console.error(error) } finally { saving.value = false }
}

onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  try {
    const [tagRows, competitionRows, profile] = await Promise.all([listSkillTags(), listCompetitions(), getMyTeamProfile()])
    tags.value = tagRows
    competitions.value = competitionRows
    selectedTags.value = profile.skillTags
    weeklyHours.value = profile.weeklyHours || (profile.skillTags.length || profile.targetEvent ? 0 : 10)
    targetEvent.value = profile.targetEvent || ''
  } catch (error) { console.error(error) }
})
</script>
