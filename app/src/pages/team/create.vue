<template>
  <view class="page ul-page create-page">
    <view>
      <text class="ul-eyebrow">BUILD YOUR TEAM</text>
      <text class="ul-title">发起一支队伍</text>
      <text class="ul-subtitle">选好赛事，写清楚缺什么样的人，申请会以技能卡片向你涌来。</text>
    </view>
    <view class="ul-panel form-panel">
      <view class="form-section">
        <view class="section-heading">
          <text class="step-number">01</text>
          <view><text class="ul-section-title">参加哪场比赛？</text><text class="ul-help">选择赛事，或新建一个自定义赛事</text></view>
        </view>
        <view class="comp-grid">
          <button v-for="competition in competitions" :key="competition.id" class="type-choice" :class="{ 'is-active': competitionId === competition.id }" @click="competitionId = competition.id">
            <text>{{ competition.name }}</text><text v-if="competition.custom" class="custom-mark">自定义</text><text v-if="competitionId === competition.id" class="type-check">✓</text>
          </button>
        </view>
        <view class="new-comp-row">
          <input v-model="newCompetition" class="ul-input" maxlength="40" placeholder="没有想要的赛事？输入名称新建">
          <button class="ul-secondary" :disabled="creatingComp || !newCompetition.trim()" @click="addCompetition">新建</button>
        </view>
      </view>
      <view class="form-section">
        <view class="section-heading">
          <text class="step-number">02</text>
          <view><text class="ul-section-title">队伍信息</text><text class="ul-help">队名会出现在赛事聚合列表里</text></view>
        </view>
        <view class="ul-field"><text class="ul-label">队伍名称 <text class="required">*</text></text><input v-model="name" class="ul-input" maxlength="40" placeholder="例如：数模国赛冲奖队"></view>
        <view class="ul-field"><view class="ul-row"><text class="ul-label">队伍介绍</text><text class="ul-muted">选填</text></view><textarea v-model="intro" class="ul-input description" maxlength="500" placeholder="目标、节奏、氛围，或者对队友的期待…" /></view>
      </view>
      <view class="form-section">
        <view class="section-heading">
          <text class="step-number">03</text>
          <view><text class="ul-section-title">结构化缺口</text><text class="ul-help">「缺一个会建模的」——申请会按技能对上号</text></view>
        </view>
        <view v-for="(gap, index) in gaps" :key="index" class="gap-editor">
          <view class="gap-editor-top">
            <text class="gap-index">缺口 {{ index + 1 }}</text>
            <button v-if="gaps.length > 1" class="remove-gap" @click="removeGap(index)">移除</button>
          </view>
          <view class="gap-fields">
            <view class="gap-field">
              <text class="ul-label">需要什么技能</text>
              <picker :range="tagNames" :value="gapTagIndex(gap)" :data-index="index" @change="chooseGapTag">
                <view class="ul-input"><text>{{ gap.tagName || '选择技能' }}</text><text class="field-symbol">▾</text></view>
              </picker>
            </view>
            <view class="gap-field gap-field-count">
              <text class="ul-label">招几人</text>
              <view class="count-row">
                <button class="count-btn" :disabled="gap.count <= 1" @click="gap.count -= 1">−</button>
                <text class="count-number">{{ gap.count }}</text>
                <button class="count-btn" :disabled="gap.count >= 9" @click="gap.count += 1">＋</button>
              </view>
            </view>
          </view>
          <view class="ul-field"><text class="ul-label">备注</text><input v-model="gap.note" class="ul-input" maxlength="200" placeholder="例如：负责国赛 C 题的模型搭建"></view>
        </view>
        <button class="ul-secondary add-gap" :disabled="!allGapsComplete || gaps.length >= 5" @click="addGap">＋ 再加一个缺口</button>
      </view>
    </view>
    <TeamExpectations v-model="expectations" />
    <view class="publish-footer">
      <view>
        <text class="summary-title">{{ selectedCompetitionName || '请选择赛事' }} · 缺 {{ totalGapCount }} 位队友</text>
        <text class="ul-help">发布后你会自动成为队长，缺口补满时队伍自动关闭</text>
      </view>
      <button class="ul-primary" :disabled="saving || !allowed" @click="submit">{{ saving ? '发布中…' : '发布队伍' }}</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import TeamExpectations from '@/components/TeamExpectations.vue'
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { createCompetition, createTeam, listCompetitions, listSkillTags, type Competition, type SkillTag } from '@/api/team'
import { ensureCampus } from '../buddy/guard'

interface GapDraft { skillTagId: string; tagName: string; count: number; note: string }

const competitions = ref<Competition[]>([])
const tags = ref<SkillTag[]>([])
const competitionId = ref('')
const newCompetition = ref('')
const name = ref('')
const intro = ref('')
const expectations = ref<{ weeklyHours?: number; durationWeeks?: number; recruitDeadline?: string }>({})
const gaps = ref<GapDraft[]>([{ skillTagId: '', tagName: '', count: 1, note: '' }])
const creatingComp = ref(false)
const saving = ref(false)
const allowed = ref(false)

const tagNames = computed(() => tags.value.map(tag => tag.name))
const selectedCompetitionName = computed(() => competitions.value.find(c => c.id === competitionId.value)?.name ?? '')
const totalGapCount = computed(() => gaps.value.reduce((sum, gap) => sum + gap.count, 0))
const allGapsComplete = computed(() => gaps.value.every(gap => gap.skillTagId))

function gapTagIndex(gap: GapDraft) { return Math.max(tags.value.findIndex(tag => tag.id === gap.skillTagId), 0) }
function chooseGapTag(e: { detail: { value: number }; currentTarget: { dataset: { index: string } } }) {
  const gap = gaps.value[Number(e.currentTarget.dataset.index)]
  const tag = tags.value[e.detail.value]
  if (!gap || !tag) return
  gap.skillTagId = tag.id
  gap.tagName = tag.name
}
function addGap() { if (allGapsComplete.value && gaps.value.length < 5) gaps.value = [...gaps.value, { skillTagId: '', tagName: '', count: 1, note: '' }] }
function removeGap(index: number) { if (gaps.value.length > 1) gaps.value = gaps.value.filter((_, i) => i !== index) }

async function addCompetition() {
  const text = newCompetition.value.trim()
  if (!text || creatingComp.value) return
  creatingComp.value = true
  try {
    const created = await createCompetition(text)
    competitions.value = [...competitions.value, created]
    competitionId.value = created.id
    newCompetition.value = ''
    uni.showToast({ title: '赛事已创建', icon: 'none' })
  } catch (error) { console.error(error) } finally { creatingComp.value = false }
}

async function submit() {
  if (saving.value || !allowed.value) return
  if (!competitionId.value) { uni.showToast({ title: '请选择赛事', icon: 'none' }); return }
  if (!name.value.trim()) { uni.showToast({ title: '请填写队伍名称', icon: 'none' }); return }
  if (!allGapsComplete.value) { uni.showToast({ title: '请为每个缺口选择技能', icon: 'none' }); return }
  saving.value = true
  try {
    const team = await createTeam({
      ...expectations.value, name: name.value.trim(), intro: intro.value.trim(), competitionId: competitionId.value,
      gaps: gaps.value.map(gap => ({ skillTagId: gap.skillTagId, count: gap.count, note: gap.note.trim() })),
    })
    uni.redirectTo({ url: `/pages/team/detail?id=${team.id}` })
  } catch (error) { console.error(error) } finally { saving.value = false }
}

onShow(async () => {
  try {
    const user = await ensureCampus()
    allowed.value = user?.identity === 'student'
    if (user && !allowed.value) { uni.showToast({ title: '仅在校生可发起组队', icon: 'none' }); uni.navigateBack(); return }
    if (!competitions.value.length) competitions.value = await listCompetitions()
    if (!tags.value.length) tags.value = await listSkillTags()
  } catch (error) { console.error(error) }
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.page.ul-page.create-page { max-width: 820px; }
.form-panel { padding: 30px 34px; }
.form-section { display: flex; flex-direction: column; gap: 22px; }
.form-section + .form-section { margin-top: 30px; padding-top: 30px; border-top: 1px solid #edf0f6; }
.section-heading { display: flex; align-items: center; gap: 13px; }
.step-number { display: flex; align-items: center; justify-content: center; width: 35px; height: 35px; flex-shrink: 0; border-radius: 11px; background: #eef0ff; color: #6373d7; font-size: 12px; font-weight: 700; }
.comp-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.type-choice { position: relative; display: flex; align-items: center; justify-content: center; min-height: 52px; width: 100%; margin: 0; padding: 10px 14px; border: 1px solid #e9edf4; border-radius: 13px; background: #fcfcfe; color: #78839a; font-size: 13px; }
.type-choice::after { border: none; }
.type-choice.is-active { background: #eff1ff; border-color: #9eabf8; color: #5163d3; font-weight: 600; }
.custom-mark { position: absolute; top: 5px; right: 8px; font-size: 9px; color: #a97725; }
.type-check { position: absolute; top: 5px; left: 8px; font-size: 10px; }
.new-comp-row { display: flex; gap: 10px; }
.new-comp-row .ul-input { flex: 1; }
.required { color: #8291de; }
.description { height: 120px; min-height: 120px; padding: 13px 15px; line-height: 1.8; }
.gap-editor { display: flex; flex-direction: column; gap: 13px; padding: 18px; border: 1px solid #e9edf4; border-radius: 14px; background: #fcfcfe; }
.gap-editor-top { display: flex; justify-content: space-between; align-items: center; }
.gap-index { color: #5665cf; font-size: 12px; font-weight: 700; }
.remove-gap { margin: 0; padding: 4px 12px; background: transparent; color: #bc6670; font-size: 11px; }
.remove-gap::after { border: none; }
.gap-fields { display: grid; grid-template-columns: minmax(0, 1.6fr) minmax(0, 1fr); gap: 13px; }
.gap-field .ul-input { justify-content: space-between; }
.field-symbol { color: #97a3bc; font-size: 16px; }
.count-row { display: flex; align-items: center; gap: 12px; }
.count-btn { display: flex; align-items: center; justify-content: center; width: 38px; height: 38px; margin: 0; padding: 0; border: 1px solid #e7ebf3; border-radius: 11px; background: #fff; color: #626d88; font-size: 17px; }
.count-btn::after { border: none; }
.count-number { min-width: 22px; text-align: center; color: #4b5edb; font-size: 16px; font-weight: 700; }
.add-gap { min-height: 44px; }
.publish-footer { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding: 0 5px; }
.summary-title { color: #6c7790; font-size: 13px; }
.publish-footer .ul-primary { min-width: 164px; flex-shrink: 0; }
@media (max-width: 600px) {
  .form-panel { padding: 22px 19px; }
  .comp-grid { grid-template-columns: minmax(0, 1fr); }
  .gap-fields { grid-template-columns: minmax(0, 1fr); }
  .publish-footer { flex-direction: column; align-items: stretch; gap: 14px; padding: 0; }
  .publish-footer .ul-primary { width: 100%; }
  .publish-footer > view { text-align: center; }
}
</style>
