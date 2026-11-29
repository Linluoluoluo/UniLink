<template>
  <PublishComposer
    :palette="mode === 'capsule' ? 'grape' : 'lime'"
    :page-title="mode === 'capsule' ? '写时间胶囊' : '发帖到地图'"
    :action="mode === 'capsule' ? '封存胶囊' : '发布地图帖'"
    :headline="title.trim() || (mode === 'capsule' ? '写给未来' : '标记校园足迹')"
    :kind="mode === 'capsule' ? '时间胶囊' : '地图帖'"
    :mark="mode === 'capsule' ? '⏳' : '📍'"
    :steps="steps"
    fallback="/pages/map/list"
    :busy="saving"
    :disabled="!allowed"
    @publish="submit"
  >
    <PublishSection title="帖子内容" icon="◇" tone="activity" :summary="title.trim() || '待填标题'" :open="activeStep === 0" :done="steps[0]" @toggle="toggleStep(0)">
      <view class="pub-options" role="group" aria-label="帖子类型">
        <button class="pub-choice" :aria-pressed="mode === 'normal'" @click="mode = 'normal'"><text aria-hidden="true">📍</text>地图帖</button>
        <button class="pub-choice" :aria-pressed="mode === 'capsule'" @click="mode = 'capsule'"><text aria-hidden="true">⏳</text>时间胶囊</button>
      </view>
      <view class="pub-field">
        <view class="pub-field-head"><text>标题</text><text class="pub-muted">{{ title.length }}/80</text></view>
        <input v-model="title" class="pub-control" maxlength="80" aria-label="标题" :placeholder="mode === 'capsule' ? '给毕业那天的自己' : '图书馆门口的银杏黄了'">
      </view>
      <view class="pub-field"><text>正文</text><textarea v-model="content" class="pub-control pub-textarea" maxlength="2000" aria-label="正文" /></view>
      <view class="pub-field">
        <view class="pub-field-head"><text>配图</text><text class="pub-muted">{{ images.length }}/3</text></view>
        <view class="pub-options">
          <view v-for="(image, index) in images" :key="index" class="image-item">
            <image :src="image" mode="aspectFill" />
            <button class="image-remove" aria-label="移除图片" @click="removeImage(index)">×</button>
          </view>
          <button v-if="images.length < 3" class="pub-action" @click="addImage">＋ 添加图片</button>
        </view>
      </view>
    </PublishSection>
    <PublishSection title="地点" icon="⌖" tone="schedule" :summary="locationSummary || '待填地点'" :missing="!steps[1]" :open="activeStep === 1" :done="steps[1]" @toggle="toggleStep(1)">
      <CompactChoicePicker v-if="places.length" label="校园地点" :summary="placeName || '选择预设地点'" :options="placeOptions" :selected="[selectedPlace]" @choose="selectPlace" />
      <view class="pub-field">
        <text>自定义地点</text>
        <view class="pub-place">
          <text class="pub-place-icon" aria-hidden="true">⌖</text>
          <input v-model="customLocation" class="pub-control" maxlength="120" aria-label="自定义地点" placeholder="例如：图书馆一楼入口" @input="onCustomLocation">
          <button v-if="customLocation" class="pub-clear" aria-label="清空地点" @click="customLocation = ''">×</button>
        </view>
      </view>
    </PublishSection>
    <PublishSection v-if="mode === 'capsule'" title="解锁设置" icon="◷" tone="recruit" :summary="steps[2] ? date + ' ' + time : '待选解锁时间'" :open="activeStep === 2" :done="Boolean(steps[2])" @toggle="toggleStep(2)">
      <PublishDateTime v-model:date="date" v-model:time="time" label="解锁时间" />
      <view class="pub-field">
        <CompactChoicePicker label="选择标签" :summary="selectedTags.length + ' / 5'" :options="tagOptions" :selected="selectedTags" multiple @choose="toggleTag" />
        <view v-if="selectedTags.length" class="pub-options" aria-label="已选标签">
          <button v-for="tag in selectedTags" :key="tag" class="pub-chip" aria-pressed="true" :aria-label="'移除标签 ' + tag" @click="toggleTag(tag)">{{ tag }} <text aria-hidden="true">×</text></button>
        </view>
        <view class="pub-inline">
          <input v-model="customTag" class="pub-control" maxlength="32" aria-label="自定义标签" placeholder="自定义标签" @confirm="addTag">
          <button class="pub-action" :disabled="!customTag.trim()" @click="addTag">添加</button>
        </view>
      </view>
    </PublishSection>
    <template #summary>
      <view class="pub-summary">
        <view class="pub-summary-head"><text class="pub-summary-title">发布摘要</text><text class="pub-audience">{{ mode === 'capsule' ? '解锁后本校可见' : '本校同学可见' }}</text></view>
        <view class="pub-summary-grid">
          <view class="pub-summary-detail"><text class="pub-muted">⌖ 地点</text><text class="pub-summary-value">{{ locationSummary || '待填写' }}</text></view>
          <view class="pub-summary-detail"><text class="pub-muted">{{ mode === 'capsule' ? '◷ 解锁时间' : '配图' }}</text><text class="pub-summary-value">{{ mode === 'capsule' ? date + ' ' + time : images.length + ' 张' }}</text></view>
        </view>
      </view>
    </template>
  </PublishComposer>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import CompactChoicePicker from '@/components/CompactChoicePicker.vue'
import PublishComposer from '@/components/PublishComposer.vue'
import PublishDateTime from '@/components/PublishDateTime.vue'
import PublishSection from '@/components/PublishSection.vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { createMapPost, listPlaces, listTags, type MapPlace } from '@/api/map'
import { ensureCampus } from '@/pages/buddy/guard'
import { chooseImageAsBase64 } from '@/utils/image'
const mode = ref<'normal' | 'capsule'>('normal')
const activeStep = ref(0)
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
const locationSummary = computed(() => placeName.value || customLocation.value.trim())
const tagOptions = computed(() => [...new Set([...tags.value, ...selectedTags.value])].map(value => ({ value, label: value })))
const placeOptions = computed(() => places.value.map(place => ({ value: place.id, label: place.name })))
const steps = computed(() => {
  const required = [Boolean(title.value.trim()), Boolean(locationSummary.value)]
  if (mode.value === 'capsule') required.push(new Date(date.value + 'T' + time.value + ':00+08:00').getTime() > Date.now())
  return required
})
function toggleStep(step: number) { activeStep.value = activeStep.value === step ? -1 : step }
function selectPlace(placeId: string) {
  selectedPlace.value = selectedPlace.value === placeId ? '' : placeId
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
  if (!title.value.trim()) { activeStep.value = 0; uni.showToast({ title: '请填写标题', icon: 'none' }); return }
  const place = places.value.find(item => item.id === selectedPlace.value)
  if (!place && !customLocation.value.trim()) { activeStep.value = 1; uni.showToast({ title: '请选择或填写地点', icon: 'none' }); return }
  let capsuleVisibleAt: string | null = null
  if (mode.value === 'capsule') {
    capsuleVisibleAt = `${date.value}T${time.value}:00`
    if (new Date(`${capsuleVisibleAt}+08:00`).getTime() <= Date.now()) { activeStep.value = 2; uni.showToast({ title: '解锁时间必须是未来时间', icon: 'none' }); return }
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

<style scoped>
.image-item { position: relative; display: grid; width: 84px; min-height: 84px; }
.image-item image { display: block; width: 84px; height: 84px; border-radius: 10px; }
.image-remove { position: absolute; top: 0; right: 0; min-width: 44px; min-height: 44px; padding: 0; border-radius: 0 10px 0 12px; background: #172443c9; color: #fff; font-size: 19px; }
</style>
