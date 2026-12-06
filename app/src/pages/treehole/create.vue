<template>
  <PublishComposer
    palette="blueberry"
    page-title="写树洞"
    action="匿名发布"
    headline="说给树洞听"
    kind="匿名树洞"
    mark="chat"
    :steps="[hasBody, true, true]"
    fallback="/pages/chat/list?tab=treehole"
    :busy="saving || uploading"
    :disabled="!allowed"
    @publish="submit"
  >
    <PublishSection title="心事" icon="tag" tone="activity" :summary="content.length + '/2000'" :open="open" :done="hasBody" @toggle="open = !open">
      <textarea v-model="content" class="pub-control pub-textarea pub-textarea--long" maxlength="2000" aria-label="心事" placeholder="写下想说的话" />
    </PublishSection>
    <PublishSection title="配图" icon="sparkle" tone="people" :summary="images.length ? `${images.length}/${TREEHOLE_MAX_IMAGES} 张` : '可不加'" :open="imageOpen" :done="true" @toggle="imageOpen = !imageOpen">
      <view class="pub-field">
        <text>最多 {{ TREEHOLE_MAX_IMAGES }} 张，上传时会自动去掉拍摄地点、设备等信息</text>
        <view class="hole-pick">
          <view v-for="(path, index) in images" :key="path" class="hole-pick-item">
            <image class="hole-pick-img" :src="resolveApiUrl(path)" mode="aspectFill" @click="preview(index)" />
            <view class="hole-pick-remove" role="button" aria-label="移除这张图片" @click="removeImage(index)">×</view>
          </view>
          <view v-if="images.length < TREEHOLE_MAX_IMAGES" class="hole-pick-add" role="button" :aria-disabled="uploading" aria-label="添加图片" @click="addImages">
            <text class="hole-pick-plus">{{ uploading ? '…' : '+' }}</text>
            <text class="hole-pick-tip">{{ uploading ? '上传中' : '添加图片' }}</text>
          </view>
        </view>
      </view>
    </PublishSection>
    <PublishSection title="话题" icon="tag" tone="recruit" :summary="topic ? '#' + topic : '不选话题'" :open="topicOpen" :done="true" @toggle="topicOpen = !topicOpen">
      <view class="pub-field">
        <text>选一个话题，方便同学在树洞里按话题找到你（可不选）</text>
        <view class="pub-options">
          <button class="pub-choice" :aria-pressed="!topic" @click="topic = ''">不选</button>
          <button v-for="item in treeholeTopics" :key="item" class="pub-choice" :aria-pressed="topic === item" @click="topic = item">#{{ item }}</button>
        </view>
      </view>
    </PublishSection>
    <template #summary>
      <view class="pub-summary pub-summary-head">
        <text class="pub-summary-title">匿名发布</text><text class="pub-audience">本校树洞可见 · 回复中你将显示为「洞主」</text>
      </view>
    </template>
  </PublishComposer>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import PublishComposer from '@/components/PublishComposer.vue'
import PublishSection from '@/components/PublishSection.vue'
import { onShow } from '@dcloudio/uni-app'
import { createTreeholePost, treeholeTopics, TREEHOLE_MAX_IMAGES, uploadTreeholeImage } from '@/api/treehole'
import { ensureCampus } from '@/pages/buddy/guard'
import { chooseCompressedImages } from '@/utils/image'
import { resolveApiUrl } from '@/utils/request'
const open = ref(true)
const content = ref('')
const topic = ref('')
const topicOpen = ref(true)
const imageOpen = ref(true)
const images = ref<string[]>([])
const uploading = ref(false)
const saving = ref(false)
const allowed = ref(false)
const hasBody = computed(() => Boolean(content.value.trim()) || images.value.length > 0)
onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    allowed.value = true
  } catch (error) { console.error(error) }
})
async function addImages() {
  if (uploading.value || !allowed.value) return
  const room = TREEHOLE_MAX_IMAGES - images.value.length
  if (room <= 0) return
  let paths: string[]
  try { paths = await chooseCompressedImages(room) } catch (error) { console.error(error); return }
  if (!paths.length) return
  uploading.value = true
  try {
    for (const path of paths.slice(0, room)) {
      const { imageUrl } = await uploadTreeholeImage(path)
      images.value = [...images.value, imageUrl]
    }
  } catch (error) { console.error(error) }
  finally { uploading.value = false }
}
function removeImage(index: number) { images.value = images.value.filter((_, i) => i !== index) }
function preview(index: number) {
  const urls = images.value.map(resolveApiUrl)
  uni.previewImage({ urls, current: urls[index] })
}
async function submit() {
  if (saving.value || uploading.value || !allowed.value) return
  if (!hasBody.value) { open.value = true; uni.showToast({ title: '写点什么或配一张图吧', icon: 'none' }); return }
  saving.value = true
  try {
    const post = await createTreeholePost({ content: content.value, topic: topic.value || null, images: images.value })
    uni.redirectTo({ url: `/pages/treehole/detail?id=${post.id}` })
  } catch (error) { console.error(error) }
  finally { saving.value = false }
}
</script>

<style scoped>
.hole-pick { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; margin-top: 4px; }
.hole-pick-item { position: relative; aspect-ratio: 1 / 1; }
.hole-pick-img { display: block; width: 100%; height: 100%; border-radius: 10px; background: var(--td-bg-color-secondarycontainer, #f3f3f3); }
.hole-pick-remove { position: absolute; top: 4px; right: 4px; display: flex; align-items: center; justify-content: center; width: 26px; height: 26px; border-radius: 50%; background: rgba(0, 0, 0, 0.55); color: #fff; font-size: 18px; line-height: 1; cursor: pointer; }
.hole-pick-add { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 2px; aspect-ratio: 1 / 1; border: 1.5px dashed var(--td-component-border, #dcdcdc); border-radius: 10px; color: var(--td-text-color-secondary, #666); cursor: pointer; }
.hole-pick-add[aria-disabled='true'] { opacity: 0.6; cursor: progress; }
.hole-pick-plus { font-size: 28px; font-weight: 300; line-height: 1; }
.hole-pick-tip { font-size: 12px; font-weight: 500; }
</style>
