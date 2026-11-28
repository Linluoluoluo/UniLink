<template>
  <PublishComposer
    palette="blueberry"
    page-title="写树洞"
    action="匿名发布"
    headline="说给树洞听"
    kind="匿名树洞"
    mark="💬"
    :steps="[Boolean(content.trim())]"
    fallback="/pages/treehole/list"
    :busy="saving"
    :disabled="!allowed"
    @publish="submit"
  >
    <PublishSection title="心事" icon="◇" tone="activity" :summary="content.length + '/2000'" :open="open" :done="Boolean(content.trim())" @toggle="open = !open">
      <textarea v-model="content" class="pub-control pub-textarea pub-textarea--long" maxlength="2000" aria-label="心事" placeholder="写下想说的话" />
    </PublishSection>
    <template #summary>
      <view class="pub-summary pub-summary-head">
        <text class="pub-summary-title">匿名发布</text><text class="pub-audience">本校树洞可见</text>
      </view>
    </template>
  </PublishComposer>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import PublishComposer from '@/components/PublishComposer.vue'
import PublishSection from '@/components/PublishSection.vue'
import { onShow } from '@dcloudio/uni-app'
import { createTreeholePost } from '@/api/treehole'
import { ensureCampus } from '@/pages/buddy/guard'
const open = ref(true)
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
  if (!content.value.trim()) { open.value = true; uni.showToast({ title: '先写下你的心事吧', icon: 'none' }); return }
  saving.value = true
  try {
    const post = await createTreeholePost({ content: content.value })
    uni.redirectTo({ url: `/pages/treehole/detail?id=${post.id}` })
  } catch (error) { console.error(error) }
  finally { saving.value = false }
}
</script>
