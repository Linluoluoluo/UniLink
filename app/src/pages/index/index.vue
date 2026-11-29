<template>
  <view class="page refined-page rf-campus ul-page campus-page">
    <view v-if="campus" class="campus-top">
      <button class="campus-back" aria-label="返回" @click="back"><RecruitmentIcon name="next" /><text>返回</text></button>
      <text v-if="schoolName" class="campus-school">{{ schoolName }}<template v-if="alumni"> · 校友</template></text>
    </view>
    <template v-if="ready && campus">
      <button class="campus-map" @click="open('/pages/map/list')">
        <view class="campus-map-art" aria-hidden="true">
          <view class="campus-map-route" />
          <view class="campus-map-pin"><RecruitmentIcon name="place" /></view>
        </view>
        <view class="campus-feature">
          <view><text class="campus-feature-title">地图与时间胶囊</text><text v-if="mapPost" class="campus-preview">{{ mapPost.title }}</text></view>
          <RecruitmentIcon name="next" />
        </view>
      </button>
      <view class="campus-community">
        <button class="campus-card campus-card--tree" @click="open('/pages/treehole/list')">
          <view class="campus-card-head">
            <view class="campus-card-icon"><RecruitmentIcon name="chat" /></view>
            <text class="campus-card-title">树洞</text><RecruitmentIcon name="next" />
          </view>
          <text v-if="treePost?.content" class="campus-excerpt">{{ treePost.content }}</text>
          <text v-if="treePost" class="campus-caption">{{ treePost.anonymousNickname }} · {{ timeAgo(treePost.createdAt) }}</text>
          <text v-else class="campus-caption">同校匿名交流</text>
        </button>
        <button class="campus-card campus-card--reunion" @click="open('/pages/reunion/list')">
          <image class="campus-reunion-photo" mode="aspectFill" src="/static/reunion-campus.jpg" />
          <view class="campus-card-head">
            <view class="campus-card-icon"><RecruitmentIcon name="campus" /></view>
            <text class="campus-card-title">回校局</text><RecruitmentIcon name="next" />
          </view>
          <text v-if="reunion" class="campus-excerpt">{{ reunion.title }}</text>
          <text v-if="reunion" class="campus-caption">{{ beijingTime(reunion.activityTime).slice(5) }} · {{ reunion.locationText }}</text>
          <text v-else class="campus-caption">校友返校活动</text>
        </button>
      </view>
    </template>
    <view v-else-if="failed" class="ul-panel ul-state">
      <text class="ul-state-title">暂时无法进入校园</text>
      <button class="ul-secondary" @click="load">重试</button>
    </view>
    <text v-else class="ul-muted" role="status">正在进入校园…</text>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { beijingTime } from '@/api/buddy'
import { listMapPosts, listReunions, type MapPost, type ReunionPost } from '@/api/map'
import { listTreeholePosts, timeAgo, type TreeholePost } from '@/api/treehole'
import { ensureCampus } from '../buddy/guard'

const campus = ref(false)
const ready = ref(false)
const failed = ref(false)
const alumni = ref(false)
const schoolName = ref('')
const mapPost = ref<MapPost>()
const treePost = ref<TreeholePost>()
const reunion = ref<ReunionPost>()
let loading = false

function home() {
  uni.reLaunch({ url: alumni.value ? '/pages/reunion/list' : '/pages/buddy/list' })
}

function back() {
  if (getCurrentPages().length > 1) uni.navigateBack({ fail: home })
  else home()
}

function open(url: string) {
  if (alumni.value && url === '/pages/reunion/list') uni.reLaunch({ url })
  else uni.navigateTo({ url })
}

async function load() {
  if (loading) return
  loading = true
  failed.value = false
  try {
    const user = await ensureCampus()
    if (!user) return
    alumni.value = user.identity === 'alumni'
    schoolName.value = user.schoolName || '同校社区'
    if (!campus.value) { home(); return }
    ready.value = true
    await Promise.allSettled([
      listMapPosts('all', '', 1).then(result => { mapPost.value = result.items[0] }),
      listTreeholePosts(1).then(result => { treePost.value = result.items[0] }),
      listReunions('active', 1).then(result => { reunion.value = result.items[0] }),
    ])
  } catch (error) {
    failed.value = true
    console.error(error)
  } finally { loading = false }
}

onLoad(options => {
  campus.value = options?.view === 'campus'
  if (campus.value) uni.setNavigationBarTitle({ title: '校园' })
})
onShow(load)
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped src="../../components/refined-mobile.css"></style>
<style scoped>
.campus-top { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.campus-back { display: inline-flex; gap: 4px; align-items: center; min-height: 44px; margin: 0; padding: 0 12px; border: 1px solid var(--rf-line); border-radius: 10px; color: var(--rf-accent); background: var(--rf-surface); font-size: 13px; font-weight: 650; }
.campus-back .recruitment-icon { transform: rotate(180deg); }
.campus-school { padding: 5px 9px; border-radius: 7px; background: var(--rf-soft); color: var(--rf-accent); font-size: 12px; }
.campus-map, .campus-card { width: 100%; min-width: 0; display: grid; margin: 0; padding: 0; overflow: hidden; border: 1px solid var(--rf-line); border-radius: 17px; background: var(--rf-surface); color: var(--rf-ink); text-align: left; line-height: 1.42; }
.campus-map-art { position: relative; overflow: hidden; min-height: clamp(118px, 21vh, 202px); background: repeating-linear-gradient(143deg, transparent 0 40px,#fff9e7 41px 46px, transparent 47px 74px), repeating-linear-gradient(17deg,#e6ecdb 0 27px,#ccd8ba 28px 29px,#e6ecdb 30px 53px); }
.campus-map-route { position: absolute; top: 39%; left: 20%; width: 62%; height: 65%; border: 3px dashed #607e54; border-right: 0; border-bottom: 0; border-radius: 32px 0 0; transform: rotate(-11deg); }
.campus-map-pin { position: absolute; display: grid; place-items: center; top: 24%; left: 59%; width: 44px; height: 44px; border: 2px solid #fffdf4; border-radius: 15px; background: #345140; color: #fff; --recruit-icon-size: 24px; box-shadow: 0 6px 16px #253e3033; }
.campus-feature { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 13px 15px; }
.campus-feature-title { display: block; font-size: 19px; font-weight: 750; }
.campus-preview { display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 1; overflow: hidden; margin-top: 3px; color: var(--rf-muted); font-size: 13px; }
.campus-community { display: grid; gap: 11px; }
.campus-card { gap: 9px; align-content: start; padding: 12px; }
.campus-card--tree { background: #f6edf8; border-color: #e8ddeb; }
.campus-card--reunion { background: #f9efda; border-color: #eadfc5; }
.campus-card-head { display: grid; grid-template-columns: 34px 1fr auto; align-items: center; gap: 8px; }
.campus-card-icon { display: grid; place-items: center; width: 34px; height: 34px; border-radius: 10px; color: #4c395a; background: #ebddef; }
.campus-card--reunion .campus-card-icon { color: #6e4c23; background: #f0dfb9; }
.campus-card-title { font-size: 15px; font-weight: 750; }
.campus-excerpt { display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; overflow: hidden; overflow-wrap: anywhere; font-size: 14px; padding-inline: 2px; }
.campus-caption { font-size: 11px; color: var(--rf-muted); padding-inline: 2px; }
.campus-reunion-photo { display: block; width: 100%; height: 84px; border-radius: 9px; }
@media (min-width: 600px) { .campus-community { grid-template-columns: 1fr 1fr; } }
</style>
