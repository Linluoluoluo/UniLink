<template>
  <view class="page ul-page create-page">
    <view><text class="ul-eyebrow">SPEAK TO THE TREEHOLE</text><text class="ul-title">说给树洞听</text><text class="ul-subtitle">说出来，会好一点。没人知道你是谁。</text></view>
    <view class="ul-panel form-panel">
      <view class="form-section">
        <view class="section-heading"><text class="step-number">01</text><view><text class="ul-section-title">你的心事</text><text class="ul-help">纯文字，写进本校树洞；仅已认证的校内同学可见</text></view></view>
        <view class="ul-field"><view class="ul-row"><text class="ul-label">内容 <text class="required">*</text></text><text class="ul-muted">{{ content.length }}/2000</text></view><textarea v-model="content" class="ul-input compose" maxlength="2000" placeholder="难过的事、开心的事、不敢说的事，都可以写在这里…" /></view>
        <view class="anon-note"><text>🎭</text><text>发布后你会获得一个随机匿名昵称（例如「池塘边的鲨鱼 #347」），前台任何接口都不会返回你的真实身份；违规内容会被举报下架，请保持善意。</text></view>
      </view>
    </view>
    <view class="publish-footer"><view><text class="summary-title">🎭 匿名发布 · 仅本校树洞可见</text><text class="ul-help">发帖后不可编辑，抱抱是这里唯一的回应方式</text></view><button class="ul-primary" :disabled="saving || !allowed" @click="submit">{{ saving ? '正在投进树洞…' : '匿名发布' }} <text v-if="!saving">↗</text></button></view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { createTreeholePost } from '@/api/treehole'
import { ensureCampus } from '@/pages/buddy/guard'
const content = ref('')
const saving = ref(false)
const allowed = ref(false)
onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    allowed.value = true
  } catch (error) { console.error(error) }
})
async function submit() {
  if (saving.value || !allowed.value) return
  if (!content.value.trim()) { uni.showToast({ title: '先写下你的心事吧', icon: 'none' }); return }
  saving.value = true
  try {
    const post = await createTreeholePost({ content: content.value })
    uni.redirectTo({ url: `/pages/treehole/detail?id=${post.id}` })
  } catch (error) { console.error(error) }
  finally { saving.value = false }
}
</script>

<style scoped src="../map/map-ui.css"></style>
<style scoped src="./treehole-ui.css"></style>
<style scoped>
.page.ul-page.create-page { max-width: 820px; }
</style>
