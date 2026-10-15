<template>
  <view class="page ul-page match-page">
    <view>
      <text class="ul-eyebrow">REVERSE MATCH</text>
      <text class="ul-title">这些队缺你</text>
      <text class="ul-subtitle">按你的目标赛事与技能标签，反查还在缺人的队伍。</text>
    </view>
    <view v-if="needProfile" class="ul-panel ul-state">
      <text class="ul-state-symbol">✎</text>
      <text class="ul-state-title">先完善技能卡</text>
      <text class="ul-muted">填好技能标签与目标赛事，这里就会列出缺你的队伍。</text>
      <button class="ul-primary" @click="goProfile">去完善技能卡</button>
    </view>
    <view v-else-if="loadError" class="ul-panel ul-state">
      <text class="ul-state-symbol">↻</text>
      <text class="ul-state-title">暂时没加载出来</text>
      <button class="ul-secondary" @click="load">重新加载</button>
    </view>
    <view v-else-if="!matches.length && !loading" class="ul-panel ul-state">
      <text class="ul-state-symbol">⟡</text>
      <text class="ul-state-title">目标赛事下暂无缺口匹配</text>
      <text class="ul-muted">可以换一个目标赛事，或去招募列表逛逛。</text>
      <button class="ul-secondary" @click="goList">去看招募列表</button>
    </view>
    <view v-for="match in matches" :key="match.teamId" class="ul-panel match-card" @click="openTeam(match.teamId)">
      <view class="ul-row">
        <view class="match-head">
          <text class="ul-tag">{{ match.competitionName }}</text>
          <text class="match-title">{{ match.teamName }}</text>
        </view>
        <view class="match-count">
          <text class="match-number">{{ match.matches }}</text>
          <text class="ul-muted">个缺口等你</text>
        </view>
      </view>
      <view class="missing-tags">
        <text v-for="tag in match.missingTags" :key="tag" class="ul-tag ul-tag--amber">缺 {{ tag }}</text>
      </view>
      <view class="match-footer"><text class="ul-muted">按你的技能匹配出的缺口</text><text class="match-arrow">↗</text></view>
    </view>
    <text v-if="loading" class="loading-text">正在为你匹配…</text>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { getMyTeamProfile, listMatchingTeams, type TeamMatching } from '@/api/team'
import { ensureCampus } from '../buddy/guard'

const matches = ref<TeamMatching[]>([])
const loading = ref(false)
const loadError = ref(false)
const needProfile = ref(false)

async function load() {
  loading.value = true
  loadError.value = false
  needProfile.value = false
  try {
    const profile = await getMyTeamProfile()
    if (!profile.targetEvent) { needProfile.value = true; return }
    matches.value = await listMatchingTeams()
  } catch (error) {
    loadError.value = true
    console.error(error)
  } finally { loading.value = false }
}

function goProfile() { uni.redirectTo({ url: '/pages/team/profile' }) }
function goList() { uni.redirectTo({ url: '/pages/team/list' }) }
function openTeam(id: string) { uni.navigateTo({ url: `/pages/team/detail?id=${id}` }) }

onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  await load()
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.page.ul-page.match-page { max-width: 780px; }
.match-card { cursor: pointer; }
.match-head { display: flex; flex-direction: column; gap: 10px; min-width: 0; }
.match-title { display: block; color: #26324d; font-size: 19px; font-weight: 700; overflow-wrap: anywhere; }
.match-count { display: flex; flex-direction: column; align-items: center; flex-shrink: 0; padding: 8px 16px; border-radius: 13px; background: #fff8e8; }
.match-number { color: #a97725; font-size: 24px; font-weight: 800; line-height: 1.2; }
.missing-tags { display: flex; flex-wrap: wrap; gap: 8px; margin: 18px 0 14px; }
.match-footer { display: flex; justify-content: space-between; align-items: center; padding-top: 14px; border-top: 1px solid #f0f2f7; }
.match-arrow { color: #a1ace3; font-size: 18px; }
.loading-text { text-align: center; color: #929db3; font-size: 12px; }
</style>
