<template>
  <view class="page ul-page create-page">
    <view><text class="ul-eyebrow">MARK A MOMENT</text><text class="ul-title">在地图上留下一笔</text><text class="ul-subtitle">写一篇校园足迹，或封存一颗寄给未来的时间胶囊。</text></view>
    <view class="ul-panel form-panel">
      <view class="form-section">
        <view class="section-heading"><text class="step-number">01</text><view><text class="ul-section-title">想留下什么？</text><text class="ul-help">地图帖对所有人可见，胶囊要到约定时间才解锁</text></view></view>
        <view class="toggle-grid"><button class="toggle-choice" :class="{ 'is-active': mode === 'normal' }" @click="mode = 'normal'"><text class="toggle-icon">📍</text><text>地图帖</text><text v-if="mode === 'normal'" class="toggle-check">✓</text></button><button class="toggle-choice" :class="{ 'is-active': mode === 'capsule' }" @click="mode = 'capsule'"><text class="toggle-icon">⏳</text><text>时间胶囊</text><text v-if="mode === 'capsule'" class="toggle-check">✓</text></button></view>
        <view class="ul-field"><view class="ul-row"><text class="ul-label">标题 <text class="required">*</text></text><text class="ul-muted">{{ title.length }}/80</text></view><input v-model="title" class="ul-input" maxlength="80" :placeholder="mode === 'capsule' ? '例如：给毕业那天的自己' : '例如：图书馆门口的银杏黄了'"></view>
        <view class="ul-field"><view class="ul-row"><text class="ul-label">正文</text><text class="ul-muted">{{ content.length }}/2000</text></view><textarea v-model="content" class="ul-input description" maxlength="2000" placeholder="写下此刻的心情、故事，或者想对未来说的话…"></textarea></view>
        <view class="ul-field"><text class="ul-label">配图</text><view class="image-row"><view v-for="(image, index) in images" :key="image" class="image-item"><image class="preview-image" :src="image" mode="aspectFill" /><text class="image-remove" @click="removeImage(index)">×</text></view><button v-if="images.length < 3" class="add-image" @click="addImage"><text class="add-symbol">＋</text><text>添加图片</text></button></view><text class="ul-help">最多 3 张，从相册选择或拍照</text></view>
      </view>
      <view class="form-section">
        <view class="section-heading"><text class="step-number">02</text><view><text class="ul-section-title">在哪里发生？</text><text class="ul-help">从预设地点中选择，或自己填写一个位置</text></view></view>
        <view class="ul-field"><text class="ul-label">预设地点</text><view class="place-chips"><button v-for="place in places" :key="place.id" class="ul-chip" :class="{ 'is-active': selectedPlace === place.id }" @click="selectPlace(place)">{{ place.name }}</button></view></view>
        <view class="ul-field"><text class="ul-label">或填写自定义地点</text><input v-model="customLocation" class="ul-input" maxlength="120" placeholder="具体一点，例如：图书馆一楼入口" @input="onCustomLocation"></view>
      </view>
      <view v-if="mode === 'capsule'" class="form-section">
        <view class="section-heading"><text class="step-number">03</text><view><text class="ul-section-title">约定什么时候打开？</text><text class="ul-help">解锁前谁也看不到（包括你自己），解锁后保留 7 天</text></view></view>
        <view class="ul-grid-two"><view class="ul-field"><text class="ul-label">解锁日期 <text class="required">*</text></text><picker mode="date" :value="date" @change="chooseDate"><view class="ul-input"><text>{{ date }}</text><text class="field-symbol">▦</text></view></picker></view><view class="ul-field"><text class="ul-label">解锁时间 <text class="required">*</text></text><picker mode="time" :value="time" @change="chooseTime"><view class="ul-input"><text>{{ time }}</text><text class="field-symbol">◷</text></view></picker></view></view>
        <view class="ul-field"><text class="ul-label">标签（最多 5 个）</text><view class="place-chips"><button v-for="tag in tags" :key="tag" class="ul-chip" :class="{ 'is-active': selectedTags.includes(tag) }" @click="toggleTag(tag)">{{ tag }}</button></view></view>
        <view class="ul-field"><text class="ul-label">自定义标签</text><view class="tag-add-row"><input v-model="customTag" class="ul-input" maxlength="32" placeholder="最多 32 字，例如：毕业季"><button class="ul-secondary" @click="addTag">添加</button></view><text class="ul-help">已选 {{ selectedTags.length }}/5 个标签</text></view>
      </view>
    </view>
    <view class="publish-footer"><view><text class="summary-title">{{ mode === 'capsule' ? '⏳ 时间胶囊' : '📍 地图帖' }} · {{ placeName || customLocation.trim() || '—' }}</text><text class="ul-help">{{ mode === 'capsule' ? '发布后立即封存，解锁前对所有人不可见' : '发布后立即可见，7 天后自动淡出' }}</text></view><button class="ul-primary" :disabled="saving || !allowed" @click="submit">{{ saving ? '发布中…' : mode === 'capsule' ? '封存胶囊' : '发布地图帖' }} <text v-if="!saving">↗</text></button></view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { createMapPost, listPlaces, listTags, type MapPlace } from '@/api/map'
import { ensureCampus } from '@/pages/buddy/guard'
import { chooseImageAsBase64 } from '@/utils/image'
const mode = ref<'normal' | 'capsule'>('normal')
const title = ref(''), content = ref(''), customLocation = ref(''), customTag = ref('')
const images = ref<string[]>([])
const places = ref<MapPlace[]>([])
const tags = ref<string[]>([])
const selectedPlace = ref('')
const selectedTags = ref<string[]>([])
const saving = ref(false), allowed = ref(false)
const date = ref(new Date(Date.now() + 32 * 3600000).toISOString().slice(0, 10))
const time = ref('12:00')
const placeName = computed(() => places.value.find(place => place.id === selectedPlace.value)?.name ?? '')
onLoad(options => { if (options?.mode === 'capsule') mode.value = 'capsule' })
function chooseDate(e: { detail: { value: string } }) { date.value = e.detail.value }
function chooseTime(e: { detail: { value: string } }) { time.value = e.detail.value }
function selectPlace(place: MapPlace) {
  selectedPlace.value = selectedPlace.value === place.id ? '' : place.id
  if (selectedPlace.value) customLocation.value = ''
}
function onCustomLocation() { if (customLocation.value.trim()) selectedPlace.value = '' }
function toggleTag(tag: string) {
  const index = selectedTags.value.indexOf(tag)
  if (index >= 0) { selectedTags.value.splice(index, 1); return }
  if (selectedTags.value.length >= 5) { uni.showToast({ title: '最多选择 5 个标签', icon: 'none' }); return }
  selectedTags.value.push(tag)
}
function addTag() {
  const tag = customTag.value.trim()
  if (!tag) return
  if (selectedTags.value.includes(tag)) { customTag.value = ''; return }
  if (selectedTags.value.length >= 5) { uni.showToast({ title: '最多选择 5 个标签', icon: 'none' }); return }
  selectedTags.value.push(tag); customTag.value = ''
}
async function addImage() {
  if (images.value.length >= 3) return
  try { images.value.push(await chooseImageAsBase64()) } catch (error) { console.error(error) }
}
function removeImage(index: number) { images.value.splice(index, 1) }
onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    allowed.value = true
    const [placeList, tagList] = await Promise.all([listPlaces(), listTags()])
    places.value = placeList; tags.value = tagList
  } catch (error) { console.error(error) }
})
async function submit() {
  if (saving.value || !allowed.value) return
  if (!title.value.trim()) { uni.showToast({ title: '请填写标题', icon: 'none' }); return }
  const place = places.value.find(item => item.id === selectedPlace.value)
  if (!place && !customLocation.value.trim()) { uni.showToast({ title: '请选择或填写地点', icon: 'none' }); return }
  let capsuleVisibleAt: string | null = null
  if (mode.value === 'capsule') {
    capsuleVisibleAt = `${date.value}T${time.value}:00`
    if (new Date(`${capsuleVisibleAt}+08:00`).getTime() <= Date.now()) { uni.showToast({ title: '解锁时间必须是未来时间', icon: 'none' }); return }
  }
  saving.value = true
  try {
    const post = await createMapPost({
      title: title.value.trim(), content: content.value, visibilityMode: mode.value, capsuleVisibleAt,
      locationName: place?.name ?? null, locationText: place ? null : customLocation.value.trim(),
      lng: place?.lng ?? null, lat: place?.lat ?? null,
      images: images.value, tags: mode.value === 'capsule' ? selectedTags.value : [],
    })
    uni.redirectTo({ url: `/pages/map/detail?id=${post.id}` })
  } catch (error) { console.error(error) }
  finally { saving.value = false }
}
</script>

<style scoped src="./map-ui.css"></style>
<style scoped>
.page.ul-page.create-page { max-width: 820px; }
</style>
