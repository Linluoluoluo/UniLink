<template>
  <view v-if="profile" class="ul-panel reliability">
    <view class="ul-row"><text class="ul-section-title">我的靠谱名片</text><text class="ul-tag" :class="profile.score >= 10 ? 'ul-tag--green' : ''">{{ profile.score >= 10 ? '✦ 已解锁靠谱置顶' : '每一次赴约，都算数' }}</text></view>
    <text class="reliability-copy">{{ profile.successCount + profile.noShowCount === 0 ? '暂无记录' : `赴约 ${profile.successCount} 次，缺席 ${profile.noShowCount} 次` }}</text>
    <view class="stats"><view class="stat"><text class="stat-number">{{ profile.successCount }}</text><text class="stat-label">赴约次数</text></view><view class="stat"><text class="stat-number muted-number">{{ profile.noShowCount }}</text><text class="stat-label">缺席次数</text></view><view class="stat score-stat"><text class="stat-number">{{ profile.score }}</text><text class="stat-label">靠谱值</text></view></view>
    <view class="ul-progress"><view class="ul-progress-fill" :style="{ width: `${Math.min(profile.score / 10 * 100, 100)}%` }" /></view><text class="score-help">{{ profile.score >= 10 ? '你的搭子帖将优先展示，继续保持！' : `距离靠谱置顶还差 ${10 - profile.score} 分` }}</text>
    <view class="exempt-row"><view><text class="exempt-symbol">◇</text><text>本月请假豁免</text></view><text :class="profile.exemptAvailable ? 'exempt-available' : 'exempt-used'">{{ profile.exemptAvailable ? '1 次可用' : '已使用' }}</text></view>
    <button v-for="notice in notices" :key="notice.id" class="notice" @click="read(notice.id)"><text>{{ notice.message }}</text><text class="notice-action">标为已读 ✓</text></button>
    <button class="history-link" @click="history"><text>我的搭子局与赴约确认</text><text>→</text></button>
  </view>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { getPunctuality, getPunctualityNotices, readPunctualityNotice, type PunctualityProfile, type PunctualityNotice } from '@/api/punctuality'
const profile = ref<PunctualityProfile | null>(null), notices = ref<PunctualityNotice[]>([])
async function refresh() {
  try { [profile.value, notices.value] = await Promise.all([getPunctuality(), getPunctualityNotices()]) }
  catch (error) { console.error(error) }
}
async function read(id: string) {
  try { await readPunctualityNotice(id); notices.value = notices.value.filter(n => n.id !== id) }
  catch (error) { console.error(error) }
}
function history() { uni.navigateTo({ url: '/pages/buddy/list?mode=participating' }) }
defineExpose({ refresh })
</script>
<style scoped>
@import '../pages/buddy/buddy-ui.css';
.reliability { width: 100%; display: flex; flex-direction: column; padding: 27px 28px; }.reliability .ul-tag { font-size: 10px; padding: 4px 8px; }.reliability .ul-section-title { font-size: 17px; }.reliability-copy { display: block; margin-top: 11px; color: #7c899f; font-size: 11px; }
.stats { display: flex; margin: 25px 0 23px; }.stat { display: flex; flex-direction: column; gap: 5px; flex: 1; text-align: center; }.stat + .stat { border-left: 1px solid #eef0f6; }.stat-number { color: #536288; font-size: 32px; font-weight: 750; line-height: 1.3; }.muted-number { color: #a4adc2; }.score-stat .stat-number { color: #596cec; }.stat-label { color: #7d899e; font-size: 11px; }.score-help { display: block; margin-top: 9px; color: #7d899e; font-size: 10px; }
.exempt-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin: 19px 0 0; padding: 12px 14px; background: #f8fafc; border-radius: 11px; font-size: 11px; color: #728199; }.exempt-row > view { display: flex; align-items: center; gap: 8px; }.exempt-symbol { color: #8ebfa9; font-size: 19px; line-height: 1; }.exempt-available { color: #5b9e82; }.exempt-used { color: #a8aebd; }
.notice { display: flex; justify-content: space-between; gap: 12px; margin: 12px 0 0; padding: 12px; border-radius: 10px; background: #fff7e7; color: #af8c4d; font-size: 11px; line-height: 1.6; text-align: left; }.notice::after { border: none; }.notice-action { flex-shrink: 0; color: #baa174; font-size: 10px; }.history-link { display: flex; align-items: center; justify-content: space-between; width: 100%; margin: 18px 0 0; padding: 15px 0 0; background: transparent; border-top: 1px solid #edf0f6; color: #7483d0; font-size: 11px; line-height: 1.5; }.history-link::after { border: none; }
@media (max-width: 600px) { .reliability { padding: 25px; }.reliability .ul-row { gap: 8px; }.reliability .ul-section-title { font-size: 16px; }.reliability .ul-tag { font-size: 9px; } }
</style>
