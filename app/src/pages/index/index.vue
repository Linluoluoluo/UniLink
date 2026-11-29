<template>
  <view class="page refined-page rf-campus ul-page campus-page">
    <template v-if="ready && campus">
      <view class="campus-heading">
        <text class="ul-title">校园</text>
        <text class="school-chip">{{ schoolName }}<template v-if="alumni"> · 校友</template></text>
      </view>
      <button class="rf-map-preview" @click="open('/pages/map/list')">
        <view class="rf-map-pin" aria-hidden="true"><view>⌖</view></view><text class="rf-map-label">地图与时间胶囊 ›</text>
      </button>
      <view class="campus-links">
        <button v-for="item in links" :key="item.url" class="campus-link" @click="open(item.url)">
          <text class="campus-icon" :class="item.tone" aria-hidden="true">{{ item.icon }}</text>
          <view><text class="item-name">{{ item.label }}</text><text class="item-description">{{ item.description }}</text></view>
          <text class="item-arrow" aria-hidden="true">›</text>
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
import { ensureCampus } from '../buddy/guard'

const campus = ref(false)
const ready = ref(false)
const failed = ref(false)
const alumni = ref(false)
const schoolName = ref('')
const links = [
  { label: '树洞', description: '匿名发帖和同校讨论', url: '/pages/treehole/list', icon: '☾', tone: 'treehole' },
  { label: '回校局', description: '浏览校友发起的返校活动', url: '/pages/reunion/list', icon: '⌂', tone: 'reunion' },
]
let loading = false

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
    if (campus.value) ready.value = true
    else uni.reLaunch({ url: alumni.value ? '/pages/reunion/list' : '/pages/buddy/list' })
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
<style scoped>
.page.ul-page.campus-page { max-width: 700px; }
.campus-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.school-chip { padding: 5px 10px; border-radius: 9px; background: #e4f0e7; color: #27644e; font-size: 12px; }
.campus-links { display: grid; gap: 10px; }
.campus-link { display: grid; grid-template-columns: 42px minmax(0, 1fr) auto; align-items: center; gap: 13px; width: 100%; min-height: 71px; margin: 0; padding: 12px 15px; text-align: left; color: #19382d; background: #fff; border: 1px solid #e1e9e2; border-radius: 15px; }
.campus-link::after { border: 0; }
.campus-icon { display: grid; place-items: center; width: 40px; height: 40px; border-radius: 12px; font-size: 21px; }
.campus-icon.map { color: #28634f; background: #dcefe2; }
.campus-icon.treehole { color: #6d498f; background: #f0e7f9; }
.campus-icon.reunion { color: #835c1a; background: #fbefd5; }
.item-name, .item-description { display: block; line-height: 1.45; }
.item-name { font-size: 15px; font-weight: 700; }
.item-description { margin-top: 4px; color: #5f7369; font-size: 12px; }
.item-arrow { color: #39765f; font-size: 19px; }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
