<template>
  <PublishComposer
    palette="citrus"
    page-title="我的技能卡"
    action="保存技能卡"
    headline="技能与组队偏好"
    kind="科研竞赛"
    mark="🧩"
    :steps="steps"
    fallback="/pages/profile/index"
    :busy="saving"
    busy-label="保存中…"
    :disabled="!steps[0] || !targetEvent.trim()"
    @publish="save"
  >
    <PublishSection title="技能标签" icon="◇" tone="activity" :summary="'已选 ' + selectedTags.length + '/10'" :open="activeStep === 0" :done="steps[0]" @toggle="toggleStep(0)">
      <view class="pub-options" aria-label="技能标签">
        <button v-for="tag in tagNames" :key="tag" class="pub-chip" :aria-pressed="selectedTags.includes(tag)" @click="toggleTag(tag)">
          <text aria-hidden="true">{{ selectedTags.includes(tag) ? '✓' : '+' }}</text>{{ tag }}
        </button>
      </view>
      <view class="pub-inline">
        <input v-model="newTag" class="pub-control" maxlength="16" aria-label="新建技能标签" placeholder="新增技能标签" @confirm="addTag">
        <button class="pub-action" :disabled="creatingTag || !newTag.trim()" @click="addTag">新建</button>
      </view>
    </PublishSection>
    <PublishSection title="投入与目标" icon="◷" tone="schedule" :summary="targetEvent.trim() || '待填目标赛事'" :open="activeStep === 1" :done="steps[1]" @toggle="toggleStep(1)">
      <PublishStepper v-model="weeklyHours" label="每周可投入（小时）" :min="0" :max="80" />
      <view class="pub-field">
        <text>目标赛事</text>
        <input v-model="targetEvent" class="pub-control" maxlength="40" aria-label="目标赛事" placeholder="例如：数学建模竞赛">
        <view class="pub-options">
          <button v-for="name in eventNames" :key="name" class="pub-choice" :aria-pressed="targetEvent === name" @click="targetEvent = name">{{ name }}</button>
        </view>
      </view>
    </PublishSection>
    <PublishSection title="我的申请" icon="▤" tone="recruit" :summary="myApplications.length + ' 条记录'" :open="activeStep === 2" :done="false" @toggle="toggleStep(2)">
      <view class="application-tools"><button class="pub-action" :disabled="loadingMine" @click="loadMine">{{ loadingMine ? '刷新中…' : '刷新' }}</button></view>
      <text v-if="!myApplications.length && !loadingMine" class="pub-muted">暂无申请记录</text>
      <button v-for="application in myApplications" :key="application.id" class="application-row" @click="openTeam(application.teamId)">
        <view class="application-info">
          <text class="application-status" :class="'status-' + application.status">{{ applicationStatusLabel(application.status) }}</text>
          <text class="pub-muted">{{ beijingTime(application.createdAt) }} · {{ application.skillTags.join(' / ') }}</text>
        </view>
        <text aria-hidden="true">↗</text>
      </button>
    </PublishSection>
  </PublishComposer>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import PublishComposer from '@/components/PublishComposer.vue'
import PublishSection from '@/components/PublishSection.vue'
import PublishStepper from '@/components/PublishStepper.vue'
import {
  applicationStatusLabel, beijingTime, createSkillTag, getMyTeamProfile, listCompetitions,
  listMyApplications, listSkillTags, saveMyTeamProfile, type Competition, type SkillTag, type TeamApplication,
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
const myApplications = ref<TeamApplication[]>([])
const loadingMine = ref(false)

const eventNames = computed(() => [...new Set(competitions.value.map(competition => competition.name))])
const tagNames = computed(() => [...new Set([...tags.value.map(tag => tag.name), ...selectedTags.value])])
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

async function loadMine() {
  loadingMine.value = true
  try { myApplications.value = await listMyApplications() } catch (error) { console.error(error) } finally { loadingMine.value = false }
}

function openTeam(id: string) { uni.navigateTo({ url: `/pages/team/detail?id=${id}` }) }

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
  await loadMine()
})
</script>

<style scoped>
.application-tools { display: flex; justify-content: flex-end; }
.application-row { display: flex; width: 100%; min-height: 44px; align-items: center; justify-content: space-between; gap: 8px; padding: 7px 2px; border-bottom: 1px solid var(--pub-line); text-align: left; background: transparent; }
.application-info { display: grid; gap: 4px; min-width: 0; }
.application-status { font-weight: 650; }
.status-pending { color: var(--pub-gold); }
.status-accepted { color: var(--pub-green); }
.status-rejected { color: var(--pub-error); }
</style>
