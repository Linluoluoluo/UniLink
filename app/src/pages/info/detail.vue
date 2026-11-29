<template>
  <view class="page refined-page rf-campus ul-page info-detail">
    <view v-if="item" class="ul-panel info-panel">
      <view class="info-top">
        <text class="info-chip" :class="`is-${item.category}`">{{ infoCategoryLabel(item.category) }}</text>
        <text v-if="item.pinned" class="info-pin">置顶</text>
        <text class="info-source">{{ item.source }}</text>
      </view>
      <text class="info-title">{{ item.title }}</text>
      <view class="info-facts">
        <view class="info-fact"><text class="fact-label">发布时间</text><text class="fact-value">{{ beijingTime(item.publishedAt) }}</text></view>
        <view v-if="item.eventTime" class="info-fact"><text class="fact-label">{{ item.category === 'logistics' ? '生效时间' : '活动时间' }}</text><text class="fact-value">{{ beijingTime(item.eventTime) }}<text v-if="upcoming" class="fact-badge">{{ countdown }}</text></text></view>
        <view v-if="item.locationText" class="info-fact"><text class="fact-label">地点</text><text class="fact-value">{{ item.locationText }}</text></view>
      </view>
      <text class="info-content">{{ item.content || '暂无正文，请查看原文链接。' }}</text>
      <view v-if="item.link" class="info-link"><text class="info-link-text">{{ item.link }}</text><button class="ul-secondary" @click="copyLink">复制原文链接</button></view>
      <view class="info-actions">
        <button class="ul-secondary" :disabled="busy" @click="toggleFavorite">{{ item.favorited ? '已收藏' : '收藏' }} · {{ item.favoriteCount }}</button>
        <button v-if="canInviteBuddy" class="ul-primary" @click="inviteBuddy">约个搭子一起去</button>
      </view>
      <text v-if="canInviteBuddy" class="info-hint">会带着讲座时间与地点去「发起搭子局」，找同校同学结伴参加。</text>
    </view>
    <view v-else class="ul-panel ul-state">
      <text class="ul-state-title">{{ loading ? '正在加载资讯' : '资讯不存在或已下架' }}</text>
      <button v-if="!loading" class="ul-secondary" @click="load">重新加载</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { beijingTime } from '@/api/buddy'
import { favoriteInfo, getInfo, infoCategoryLabel, unfavoriteInfo, type InfoItem } from '@/api/info'
import { ensureCampus } from '../buddy/guard'

const item = ref<InfoItem | null>(null)
const loading = ref(true)
const busy = ref(false)
const student = ref(false)
let id = ''

const eventAt = computed(() => item.value?.eventTime ? new Date(`${item.value.eventTime}+08:00`).getTime() : 0)
const upcoming = computed(() => eventAt.value > Date.now())
const countdown = computed(() => {
  const hours = Math.floor((eventAt.value - Date.now()) / 3600000)
  return hours < 24 ? `${Math.max(hours, 0)} 小时后` : `${Math.floor(hours / 24)} 天后`
})
const canInviteBuddy = computed(() => student.value && item.value?.category === 'lecture' && upcoming.value)

onLoad(options => { id = String(options?.id ?? '') })
onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    student.value = user.identity === 'student'
    await load()
  } catch (error) { loading.value = false; console.error(error) }
})

async function load() {
  if (!id) return
  loading.value = true
  try { item.value = await getInfo(id) }
  catch (error) { item.value = null; console.error(error) }
  finally { loading.value = false }
}

async function toggleFavorite() {
  if (!item.value || busy.value) return
  busy.value = true
  try { item.value = item.value.favorited ? await unfavoriteInfo(id) : await favoriteInfo(id) }
  catch (error) { console.error(error) }
  finally { busy.value = false }
}

function copyLink() {
  if (item.value?.link) uni.setClipboardData({ data: item.value.link })
}

function inviteBuddy() {
  if (!item.value) return
  const query = [
    'category=campus',
    `project=${encodeURIComponent('听讲座')}`,
    `title=${encodeURIComponent(`一起去听：${item.value.title}`.slice(0, 40))}`,
    `location=${encodeURIComponent(item.value.locationText ?? '')}`,
    `time=${encodeURIComponent(item.value.eventTime ?? '')}`,
  ].join('&')
  uni.navigateTo({ url: `/pages/buddy/create?${query}` })
}
</script>

<style scoped src="../../components/refined-mobile.css"></style>
<style scoped>
.info-panel { display: grid; gap: 14px; padding: 22px; }
.info-top { display: flex; align-items: center; gap: 7px; min-width: 0; }
.info-chip { flex-shrink: 0; padding: 3px 9px; border-radius: 7px; font-size: 12px; font-weight: 700; }
.info-chip.is-academic { color: #24508f; background: #e1eaf8; }
.info-chip.is-lecture { color: #0f5f58; background: #d5ece7; }
.info-chip.is-job { color: #8a4b12; background: #f6e5d0; }
.info-chip.is-logistics { color: #5d4f8a; background: #e8e3f6; }
.info-pin { padding: 3px 7px; border-radius: 7px; color: #a03044; background: #f9e1e5; font-size: 12px; font-weight: 700; }
.info-source { min-width: 0; overflow: hidden; color: var(--rf-muted, #5f6b66); font-size: 13px; white-space: nowrap; text-overflow: ellipsis; }
.info-title { font-size: 21px; font-weight: 780; line-height: 1.4; overflow-wrap: anywhere; }
.info-facts { display: grid; gap: 10px; padding: 14px 0; border-top: 1px solid #e6ece9; border-bottom: 1px solid #e6ece9; }
.info-fact { display: grid; gap: 3px; }
.fact-label { color: var(--rf-muted, #6a7672); font-size: 11px; }
.fact-value { font-size: 14px; font-weight: 600; }
.fact-badge { margin-left: 8px; padding: 1px 7px; border-radius: 6px; color: #0f5f58; background: #d5ece7; font-size: 11px; }
.info-content { color: #3e4c47; font-size: 14px; line-height: 1.9; white-space: pre-wrap; overflow-wrap: anywhere; }
.info-link { display: grid; gap: 8px; padding: 12px; border-radius: 12px; background: #f1f5f3; }
.info-link-text { color: #2f5d8a; font-size: 12px; overflow-wrap: anywhere; }
.info-actions { display: flex; gap: 10px; }
.info-actions button { flex: 1; }
.info-hint { color: var(--rf-muted, #6a7672); font-size: 12px; }
</style>
