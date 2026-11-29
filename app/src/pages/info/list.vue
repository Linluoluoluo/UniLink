<template>
  <view class="page ul-page recruitment-page campus-hub">
    <view class="recruitment-heading">
      <view class="recruitment-label">
        <view class="recruitment-context"><RecruitmentIcon name="place" /><text>{{ schoolName || '同校社区' }}<template v-if="alumni"> · 校友</template></text></view>
        <text class="ul-title">校园</text>
      </view>
      <button class="hub-fav" :aria-pressed="favoritesOnly" @click="toggleFavorites"><RecruitmentIcon name="bookmark" />{{ favoritesOnly ? '全部资讯' : '我的收藏' }}</button>
    </view>

    <view v-if="ready" class="hub-entries" aria-label="校园功能入口">
      <button class="hub-entry hub-entry--map" @click="go('/pages/map/list')">
        <view class="hub-entry-icon"><RecruitmentIcon name="map" /></view>
        <text class="hub-entry-title">地图 · 胶囊</text><text class="hub-entry-sub">校园足迹与写给未来的信</text>
      </button>
      <button class="hub-entry hub-entry--tree" @click="go('/pages/treehole/list')">
        <view class="hub-entry-icon"><RecruitmentIcon name="chat" /></view>
        <text class="hub-entry-title">树洞</text><text class="hub-entry-sub">同校匿名倾诉与互助</text>
      </button>
      <button class="hub-entry hub-entry--reunion" @click="openReunion">
        <view class="hub-entry-icon"><RecruitmentIcon name="campus" /></view>
        <text class="hub-entry-title">回校局</text><text class="hub-entry-sub">{{ alumni ? '发起或参加校友返校' : '校友返校，欢迎在校生' }}</text>
      </button>
      <button class="hub-entry hub-entry--group" @click="go('/pages/group/list')">
        <view class="hub-entry-icon"><RecruitmentIcon name="people" /></view>
        <text class="hub-entry-title">群聊</text><text class="hub-entry-sub">搭子局与队伍一键建群</text>
      </button>
    </view>

    <view class="hub-section-head"><text class="hub-section-title">{{ favoritesOnly ? '我收藏的资讯' : '校园资讯' }}</text><text class="hub-count">{{ total }} 条</text></view>
    <view class="hub-search">
      <RecruitmentIcon name="search" />
      <input v-model="keyword" confirm-type="search" aria-label="搜索资讯" placeholder="搜索标题、来源，如：讲座、双选会" @confirm="load(false)">
      <button v-if="keyword" class="hub-clear" aria-label="清空搜索" @click="clearKeyword">×</button>
    </view>
    <view class="recruitment-filter-row" aria-label="资讯分类">
      <button v-for="item in infoCategories" :key="item.value" class="recruitment-filter" :aria-pressed="category === item.value" @click="selectCategory(item.value)">{{ item.label }}</button>
    </view>

    <view v-if="loadError" class="ul-panel ul-state">
      <text class="ul-state-title">暂时无法加载校园资讯</text>
      <button class="ul-secondary" @click="load(false)">重试</button>
    </view>
    <view v-else class="hub-feed">
      <template v-for="entry in feed" :key="entry.key">
        <button v-if="entry.type === 'info'" class="info-card" @click="openInfo(entry.item.id)">
          <view class="info-card-top">
            <text class="info-chip" :class="`is-${entry.item.category}`">{{ infoCategoryLabel(entry.item.category) }}</text>
            <text v-if="entry.item.pinned" class="info-pin">置顶</text>
            <text class="info-source">{{ entry.item.source }}</text>
          </view>
          <text class="info-title">{{ entry.item.title }}</text>
          <view v-if="entry.item.eventTime || entry.item.locationText" class="info-meta">
            <view v-if="entry.item.eventTime" class="info-meta-item"><RecruitmentIcon name="clock" /><text>{{ beijingTime(entry.item.eventTime).slice(5) }}</text></view>
            <view v-if="entry.item.locationText" class="info-meta-item"><RecruitmentIcon name="place" /><text>{{ entry.item.locationText }}</text></view>
          </view>
          <view class="info-foot"><text>{{ publishedLabel(entry.item.publishedAt) }}</text><text v-if="entry.item.favorited" class="info-faved">已收藏</text></view>
        </button>
        <view v-else class="moment-card" role="group" aria-label="此刻的校园">
          <view class="moment-head"><RecruitmentIcon name="sparkle" /><text>此刻的校园</text></view>
          <button v-for="moment in entry.moments" :key="`${moment.kind}-${moment.id}`" class="moment-row" @click="go(momentUrl(moment))">
            <text class="moment-kind">{{ momentKindLabel(moment.kind) }}</text>
            <view class="moment-body"><text class="moment-title">{{ moment.title }}</text><text class="moment-sub">{{ moment.subtitle }}</text></view>
            <RecruitmentIcon name="next" />
          </button>
        </view>
      </template>
    </view>
    <view v-if="!items.length && !loading && !loadError" class="ul-panel ul-state">
      <text class="ul-state-title">{{ favoritesOnly ? '还没有收藏的资讯' : '没有符合条件的资讯' }}</text>
      <button v-if="keyword || category || favoritesOnly" class="ul-secondary" @click="resetFilters">查看全部资讯</button>
    </view>
    <button v-if="items.length < total && !loadError" class="ul-secondary" :disabled="loading" @click="load(true)">加载更多</button>
    <text v-if="loading" class="hub-note" role="status">正在加载校园资讯…</text>
    <CoreProductNav v-if="ready" active="campus" :student="!alumni" recruitment />
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import CoreProductNav from '@/components/CoreProductNav.vue'
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { beijingTime } from '@/api/buddy'
import { infoCategories, infoCategoryLabel, listInfo, listMoments, momentUrl, type CampusMoment, type InfoItem } from '@/api/info'
import { timeAgo } from '@/api/treehole'
import { ensureCampus } from '../buddy/guard'

type FeedEntry = { type: 'info'; key: string; item: InfoItem } | { type: 'moments'; key: string; moments: CampusMoment[] }

const ready = ref(false)
const alumni = ref(false)
const schoolName = ref('')
const items = ref<InfoItem[]>([])
const moments = ref<CampusMoment[]>([])
const total = ref(0)
const loading = ref(false)
const loadError = ref(false)
const category = ref('')
const keyword = ref('')
const favoritesOnly = ref(false)
let page = 0
let revision = 0

/** 需求「每 5 条信息插入 1 条此刻的校园卡片」：每张卡片轮流取 2 条本校动态 */
const feed = computed<FeedEntry[]>(() => {
  const result: FeedEntry[] = []
  let cursor = 0
  items.value.forEach((item, index) => {
    result.push({ type: 'info', key: `info-${item.id}`, item })
    if ((index + 1) % 5 === 0 && moments.value.length && !favoritesOnly.value) {
      const picked = [moments.value[cursor % moments.value.length], moments.value[(cursor + 1) % moments.value.length]]
      cursor += 2
      const unique = picked.filter((moment, i) => picked.findIndex(other => other.id === moment.id) === i)
      result.push({ type: 'moments', key: `moments-${index}`, moments: unique })
    }
  })
  return result
})

function momentKindLabel(kind: CampusMoment['kind']) {
  return kind === 'buddy' ? '搭子局' : kind === 'reunion' ? '回校局' : '新足迹'
}

function publishedLabel(value: string) { return `${timeAgo(value)}发布` }

async function load(more = false) {
  const requestRevision = ++revision
  const nextPage = more ? page + 1 : 1
  loading.value = true
  loadError.value = false
  try {
    const result = await listInfo({ category: category.value, keyword: keyword.value.trim(), favorites: favoritesOnly.value, page: nextPage })
    if (requestRevision !== revision) return
    items.value = more ? [...items.value, ...result.items] : result.items
    total.value = Number(result.total)
    page = nextPage
  } catch (error) {
    if (requestRevision === revision) loadError.value = true
    console.error(error)
  } finally {
    if (requestRevision === revision) loading.value = false
  }
}

async function loadMoments() {
  try { moments.value = await listMoments() } catch (error) { console.error(error) }
}

function selectCategory(value: string) { category.value = value; load(false) }
function clearKeyword() { keyword.value = ''; load(false) }
function toggleFavorites() { favoritesOnly.value = !favoritesOnly.value; load(false) }
function resetFilters() { keyword.value = ''; category.value = ''; favoritesOnly.value = false; load(false) }
function go(url: string) { uni.navigateTo({ url }) }
function openInfo(id: string) { go(`/pages/info/detail?id=${id}`) }
function openReunion() {
  if (alumni.value) uni.redirectTo({ url: '/pages/reunion/list' })
  else go('/pages/reunion/list')
}

onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    alumni.value = user.identity === 'alumni'
    schoolName.value = user.schoolName || ''
    ready.value = true
    await Promise.all([load(false), loadMoments()])
  } catch (error) {
    loadError.value = true
    console.error(error)
  }
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped src="../../components/recruitment-list.css"></style>
<style scoped>
.page.ul-page.recruitment-page.campus-hub {
  --recruit-bg: #eff5f3;
  --recruit-surface: #fbfefd;
  --recruit-ink: #1f2f2c;
  --recruit-muted: #4f6762;
  --recruit-line: #d6e4e0;
  --recruit-accent: #0f5f58;
  --recruit-soft: #d5ece7;
  --recruit-shadow: #1f4a4314;
}
.hub-fav { display: inline-flex; align-items: center; gap: 5px; min-height: 40px; margin: 0; padding: 0 13px; border: 1px solid var(--recruit-line); border-radius: 12px; color: var(--recruit-accent); background: var(--recruit-surface); font-size: 13px; font-weight: 700; }
.hub-fav[aria-pressed="true"] { background: var(--recruit-soft); border-color: transparent; }
.hub-fav::after, .hub-entry::after, .info-card::after, .moment-row::after, .hub-clear::after { border: 0; }
.hub-entries { display: grid; grid-template-columns: 1fr 1fr; gap: 9px; }
.hub-entry { display: grid; justify-items: start; gap: 3px; margin: 0; padding: 12px; border: 1px solid var(--recruit-line); border-radius: 16px; background: var(--recruit-surface); color: var(--recruit-ink); text-align: left; line-height: 1.35; }
.hub-entry-icon { display: grid; place-items: center; width: 34px; height: 34px; margin-bottom: 4px; border-radius: 10px; --recruit-icon-size: 19px; }
.hub-entry--map .hub-entry-icon { color: #155e57; background: #d4ece6; }
.hub-entry--tree .hub-entry-icon { color: #5b3d6a; background: #eadff0; }
.hub-entry--reunion .hub-entry-icon { color: #7a5320; background: #f3e4c5; }
.hub-entry--group .hub-entry-icon { color: #2f4f86; background: #dfe7f6; }
.hub-entry-title { font-size: 15px; font-weight: 760; }
.hub-entry-sub { color: var(--recruit-muted); font-size: 11px; }
.hub-section-head { display: flex; align-items: baseline; justify-content: space-between; margin-top: 4px; }
.hub-section-title { font-size: 18px; font-weight: 780; }
.hub-count, .hub-note { color: var(--recruit-muted); font-size: 12px; }
.hub-note { text-align: center; }
.hub-search { display: flex; align-items: center; gap: 7px; height: 42px; padding: 0 12px; border: 1px solid var(--recruit-line); border-radius: 13px; color: var(--recruit-muted); background: var(--recruit-surface); }
.hub-search:focus-within { border-color: var(--recruit-accent); }
.hub-search input { flex: 1; min-width: 0; height: 100%; color: var(--recruit-ink); font-size: 13px; }
.hub-clear { width: 28px; height: 28px; margin: 0; padding: 0; border-radius: 50%; color: var(--recruit-muted); background: transparent; font-size: 18px; line-height: 28px; }
.hub-feed { display: grid; gap: 10px; }
.info-card { display: grid; gap: 7px; width: 100%; margin: 0; padding: 13px; border: 1px solid var(--recruit-line); border-radius: 17px; background: var(--recruit-surface); color: var(--recruit-ink); text-align: left; line-height: 1.4; box-shadow: 0 3px 11px var(--recruit-shadow); }
.info-card-top { display: flex; align-items: center; gap: 6px; min-width: 0; }
.info-chip { flex-shrink: 0; padding: 2px 8px; border-radius: 6px; font-size: 11px; font-weight: 700; }
.info-chip.is-academic { color: #24508f; background: #e1eaf8; }
.info-chip.is-lecture { color: #0f5f58; background: #d5ece7; }
.info-chip.is-job { color: #8a4b12; background: #f6e5d0; }
.info-chip.is-logistics { color: #5d4f8a; background: #e8e3f6; }
.info-pin { flex-shrink: 0; padding: 2px 6px; border-radius: 6px; color: #a03044; background: #f9e1e5; font-size: 11px; font-weight: 700; }
.info-source { min-width: 0; overflow: hidden; color: var(--recruit-muted); font-size: 12px; white-space: nowrap; text-overflow: ellipsis; }
.info-title { font-size: 15px; font-weight: 740; overflow-wrap: anywhere; }
.info-meta { display: flex; flex-wrap: wrap; gap: 4px 12px; color: var(--recruit-muted); font-size: 12px; }
.info-meta-item { display: inline-flex; align-items: center; gap: 4px; --recruit-icon-size: 13px; }
.info-foot { display: flex; justify-content: space-between; color: var(--recruit-muted); font-size: 11px; }
.info-faved { color: var(--recruit-accent); font-weight: 700; }
.moment-card { display: grid; gap: 6px; padding: 12px; border-radius: 17px; background: linear-gradient(135deg, #0f5f58, #1d7a6b); color: #effaf6; }
.moment-head { display: flex; align-items: center; gap: 6px; font-size: 13px; font-weight: 760; --recruit-icon-size: 15px; }
.moment-row { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 9px; width: 100%; margin: 0; padding: 9px 10px; border-radius: 12px; background: #ffffff1f; color: #f5fffb; text-align: left; line-height: 1.35; --recruit-icon-size: 14px; }
.moment-kind { padding: 2px 7px; border-radius: 6px; background: #ffffff2e; font-size: 11px; font-weight: 700; }
.moment-body { display: grid; min-width: 0; }
.moment-title { overflow: hidden; font-size: 14px; font-weight: 700; white-space: nowrap; text-overflow: ellipsis; }
.moment-sub { overflow: hidden; color: #cdeae2; font-size: 11px; white-space: nowrap; text-overflow: ellipsis; }
@media (min-width: 600px) { .hub-entries { grid-template-columns: repeat(4, 1fr); } }
</style>
