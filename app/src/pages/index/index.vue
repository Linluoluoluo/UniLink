<template>
  <view class="page refined-page ul-page launch-page">
    <view v-if="failed" class="ul-panel ul-state">
      <text class="ul-state-title">暂时无法进入校园</text>
      <button class="ul-secondary" @click="load">重试</button>
    </view>
    <text v-else class="ul-muted" role="status">正在进入校园…</text>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { ensureCampus } from '../buddy/guard'

const failed = ref(false)
let loading = false

async function load() {
  if (loading) return
  loading = true
  failed.value = false
  try {
    const user = await ensureCampus()
    if (user) uni.reLaunch({ url: '/pages/buddy/list' })
  } catch (error) {
    failed.value = true
    console.error(error)
  } finally { loading = false }
}

onShow(load)
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.launch-page { justify-content: center; min-height: 60vh; }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
