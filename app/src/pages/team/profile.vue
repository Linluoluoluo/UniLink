<template>
  <view class="page ul-page profile-page">
    <view>
      <text class="ul-eyebrow">MY SKILL CARD</text>
      <text class="ul-title">我的技能卡</text>
      <text class="ul-subtitle">技能越清楚，队长越容易在缺口里对上你；也是反向匹配的依据。</text>
    </view>

    <view class="ul-panel">
      <view class="ul-row"><text class="ul-section-title">技能标签</text><text class="ul-muted">已选 {{ selectedTags.length }}/10</text></view>
      <text class="ul-help">点选标签；没有的可以新建（全校共享）。</text>
      <view class="tag-cloud">
        <button v-for="tag in tags" :key="tag.id" class="ul-chip" :class="{ 'is-active': selectedTags.includes(tag.name) }" @click="toggleTag(tag.name)">{{ tag.name }}</button>
      </view>
      <view class="new-tag-row">
        <input v-model="newTag" class="ul-input" maxlength="16" placeholder="新建标签，例如：机器学习">
        <button class="ul-secondary" :disabled="creatingTag || !newTag.trim()" @click="addTag">新建</button>
      </view>
    </view>

    <view class="ul-panel">
      <text class="ul-section-title">投入与目标</text>
      <text class="ul-help">反向匹配按「目标赛事 + 技能标签」进行。</text>
      <view class="ul-grid-two">
        <view class="ul-field">
          <text class="ul-label">每周可投入（小时）</text>
          <input v-model.number="weeklyHours" class="ul-input" type="number" placeholder="例如：10">
        </view>
        <view class="ul-field">
          <text class="ul-label">目标赛事</text>
          <input v-model="targetEvent" class="ul-input" maxlength="40" placeholder="例如：数学建模竞赛">
        </view>
      </view>
      <view class="event-chips">
        <button v-for="name in eventNames" :key="name" class="ul-chip" :class="{ 'is-active': targetEvent === name }" @click="targetEvent = name">{{ name }}</button>
      </view>
      <button class="ul-primary save-btn" :disabled="saving || !selectedTags.length || !targetEvent.trim()" @click="save">{{ saving ? '保存中…' : '保存技能卡' }}</button>
    </view>

    <view class="ul-panel">
      <view class="ul-row"><text class="ul-section-title">我的申请</text><button class="ul-secondary refresh-btn" :disabled="loadingMine" @click="loadMine">↻ 刷新</button></view>
      <view v-if="!myApplications.length && !loadingMine" class="ul-state empty-state">
        <text class="ul-state-symbol">◷</text>
        <text class="ul-state-title">还没有申请记录</text>
        <text class="ul-muted">去招募列表挑一支缺你的队伍吧。</text>
      </view>
      <view class="mine-list">
        <view v-for="application in myApplications" :key="application.id" class="mine-row" @click="openTeam(application.teamId)">
          <view class="mine-info">
            <text class="mine-status" :class="`status-${application.status}`">{{ applicationStatusLabel(application.status) }}</text>
            <text class="ul-muted">{{ beijingTime(application.createdAt) }} · {{ application.skillTags.join(' / ') }}</text>
          </view>
          <text class="mine-arrow">↗</text>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import {
  applicationStatusLabel, beijingTime, createSkillTag, getMyTeamProfile, listCompetitions,
  listMyApplications, listSkillTags, saveMyTeamProfile, type Competition, type SkillTag, type TeamApplication,
} from '@/api/team'
import { ensureCampus } from '../buddy/guard'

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

const eventNames = computed(() => competitions.value.map(competition => competition.name))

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
    if (selectedTags.value.length < 10) selectedTags.value = [...selectedTags.value, created.name]
    newTag.value = ''
  } catch (error) { console.error(error) } finally { creatingTag.value = false }
}

async function save() {
  if (saving.value) return
  const hours = Number(weeklyHours.value)
  if (!Number.isInteger(hours) || hours < 0 || hours > 80) {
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
    weeklyHours.value = profile.weeklyHours || 10
    targetEvent.value = profile.targetEvent || ''
  } catch (error) { console.error(error) }
  await loadMine()
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.page.ul-page.profile-page { max-width: 820px; }
.tag-cloud, .event-chips { display: flex; flex-wrap: wrap; gap: 9px; margin-top: 16px; }
.new-tag-row { display: flex; gap: 10px; margin-top: 18px; }
.new-tag-row .ul-input { flex: 1; }
.save-btn { margin-top: 22px; }
.refresh-btn { min-height: 38px; padding: 0 14px; font-size: 12px; }
.empty-state { padding: 38px 18px; }
.mine-list { display: flex; flex-direction: column; gap: 4px; margin-top: 14px; }
.mine-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 13px 4px; border-bottom: 1px solid #f0f2f7; cursor: pointer; }
.mine-row:last-child { border-bottom: none; }
.mine-info { min-width: 0; }
.mine-status { display: block; color: #3d4a63; font-size: 14px; font-weight: 650; }
.status-pending { color: #a97725; }
.status-accepted { color: #348667; }
.status-rejected { color: #bc6670; }
.mine-arrow { color: #a1ace3; font-size: 18px; }
@media (max-width: 600px) { .ul-grid-two { grid-template-columns: minmax(0, 1fr); } }
</style>
