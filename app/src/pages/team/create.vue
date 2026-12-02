<template>
  <PublishComposer
    palette="citrus"
    page-title="发起组队"
    action="发布队伍"
    :headline="name.trim() || '招募队友'"
    :kind="selectedCompetitionName || categoryLabel"
    mark="team"
    :steps="steps"
    fallback="/pages/team/list"
    :disabled="!allowed"
    :busy="saving"
    @publish="submit"
  >
    <PublishSection title="类型与队伍" icon="tag" tone="activity" :summary="name.trim() || '待填队伍名称'" :open="activeStep === 0" :done="steps[0]" @toggle="toggleStep(0)">
      <view class="pub-field">
        <text>组队类型</text>
        <view class="pub-options">
          <button v-for="item in teamCategories" :key="item.value" class="pub-choice" :aria-pressed="category === item.value" @click="chooseCategory(item.value)">{{ item.label }}</button>
        </view>
      </view>
      <view class="pub-field">
        <text>{{ category === 'research' ? '科研方向' : '赛事' }}</text>
        <view class="pub-options">
          <button v-for="competition in categoryCompetitions" :key="competition.id" class="pub-choice" :aria-pressed="competitionId === competition.id" @click="competitionId = competition.id">{{ competition.name }}</button>
        </view>
        <view class="pub-inline">
          <input v-model="newCompetition" class="pub-control" maxlength="40" :aria-label="category === 'research' ? '自定义科研方向' : '自定义赛事'" :placeholder="category === 'research' ? '自定义科研方向，如：导师课题名' : '自定义赛事'">
          <button class="pub-action" :disabled="creatingComp || !newCompetition.trim()" @click="addCompetition">新建</button>
        </view>
      </view>
      <view class="pub-field"><text>队伍名称</text><input v-model="name" class="pub-control" maxlength="40" aria-label="队伍名称" placeholder="例如：数模国赛冲奖队"></view>
      <view class="pub-field"><text>队伍介绍</text><textarea v-model="intro" class="pub-control pub-textarea" maxlength="500" aria-label="队伍介绍" /></view>
    </PublishSection>
    <PublishSection title="招募岗位" icon="people" tone="people" :summary="gaps.length + ' 个岗位 · ' + totalGapCount + ' 人'" :open="activeStep === 1" :done="steps[1]" @toggle="toggleStep(1)">
      <view v-for="(gap, index) in gaps" :key="index" class="team-gap">
        <view class="pub-field-head"><text class="gap-name">岗位 {{ index + 1 }}</text><button v-if="gaps.length > 1" class="pub-time-clear" :aria-label="'移除岗位 ' + (index + 1)" @click="removeGap(index)">移除</button></view>
        <view class="pub-field">
          <text>技能</text>
          <picker :range="tagNames" :value="gapTagIndex(gap)" :data-index="index" :disabled="saving || !tags.length" @change="chooseGapTag">
            <view class="pub-control pub-date-tile"><view aria-hidden="true"><RecruitmentIcon name="tag" /></view><text>{{ gap.tagName || '选择技能' }}</text></view>
          </picker>
        </view>
        <PublishStepper v-model="gap.count" label="招募人数" :min="1" :max="9" :disabled="saving" />
        <view class="pub-field"><text>岗位备注</text><input v-model="gap.note" class="pub-control" maxlength="200" aria-label="岗位备注"></view>
      </view>
      <button class="pub-action" :disabled="!allGapsComplete || gaps.length >= 5" @click="addGap">＋ 添加岗位</button>
    </PublishSection>
    <PublishSection title="合作安排" icon="clock" tone="schedule" :summary="expectations.recruitDeadline ? '已设招募截止' : '选填'" :open="activeStep === 2" :done="true" @toggle="toggleStep(2)">
      <TeamExpectations v-model="expectations" />
    </PublishSection>
    <template #summary>
      <view class="pub-summary">
        <view class="pub-summary-head"><text class="pub-summary-title">招募摘要</text><text class="pub-audience">本校同学可见</text></view>
        <view class="pub-summary-grid">
          <view class="pub-summary-detail"><text class="pub-muted">{{ categoryLabel }}</text><text class="pub-summary-value">{{ selectedCompetitionName || '待选择' }}</text></view>
          <view class="pub-summary-detail"><text class="pub-muted">招募名额</text><text class="pub-summary-value">{{ totalGapCount }} 人</text></view>
        </view>
      </view>
    </template>
  </PublishComposer>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import PublishComposer from '@/components/PublishComposer.vue'
import PublishSection from '@/components/PublishSection.vue'
import PublishStepper from '@/components/PublishStepper.vue'
import TeamExpectations from '@/components/TeamExpectations.vue'
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import { createCompetition, createTeam, listCompetitions, listSkillTags, teamCategories, type Competition, type SkillTag, type TeamCategory } from '@/api/team'
import { ensureCampus } from '../buddy/guard'

interface GapDraft { skillTagId: string; tagName: string; count: number; note: string }

const competitions = ref<Competition[]>([])
const tags = ref<SkillTag[]>([])
const category = ref<TeamCategory>('competition')
const competitionId = ref('')
const newCompetition = ref('')
const name = ref('')
const activeStep = ref(0)
const intro = ref('')
const expectations = ref<{ weeklyHours?: number; durationWeeks?: number; recruitDeadline?: string }>({})
const gaps = ref<GapDraft[]>([{ skillTagId: '', tagName: '', count: 1, note: '' }])
const creatingComp = ref(false)
const saving = ref(false)
const allowed = ref(false)

const tagNames = computed(() => tags.value.map(tag => tag.name))
const selectedCompetitionName = computed(() => competitions.value.find(c => c.id === competitionId.value)?.name ?? '')
const categoryCompetitions = computed(() => competitions.value.filter(c => (c.category || 'competition') === category.value))
const categoryLabel = computed(() => category.value === 'research' ? '科研项目' : '竞赛')
const totalGapCount = computed(() => gaps.value.reduce((sum, gap) => sum + gap.count, 0))
const allGapsComplete = computed(() => gaps.value.every(gap => gap.skillTagId))

const steps = computed(() => [Boolean(competitionId.value && name.value.trim()), allGapsComplete.value, true])
function toggleStep(step: number) { activeStep.value = activeStep.value === step ? -1 : step }
function chooseCategory(value: TeamCategory) {
  if (category.value === value) return
  category.value = value
  competitionId.value = ''
}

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
    const created = await createCompetition(text, category.value)
    competitions.value = [...competitions.value, created]
    competitionId.value = created.id
    newCompetition.value = ''
    uni.showToast({ title: category.value === 'research' ? '科研方向已创建' : '赛事已创建', icon: 'none' })
  } catch (error) { console.error(error) } finally { creatingComp.value = false }
}

async function submit() {
  if (saving.value || !allowed.value) return
  if (!competitionId.value) { activeStep.value = 0; uni.showToast({ title: category.value === 'research' ? '请选择科研方向' : '请选择赛事', icon: 'none' }); return }
  if (!name.value.trim()) { activeStep.value = 0; uni.showToast({ title: '请填写队伍名称', icon: 'none' }); return }
  if (!allGapsComplete.value) { activeStep.value = 1; uni.showToast({ title: '请为每个缺口选择技能', icon: 'none' }); return }
  saving.value = true
  try {
    const team = await createTeam({
      ...expectations.value, name: name.value.trim(), intro: intro.value.trim(), competitionId: competitionId.value,
      gaps: gaps.value.map(gap => ({ skillTagId: gap.skillTagId, count: gap.count, note: gap.note.trim() })),
    })
    uni.redirectTo({ url: `/pages/team/detail?id=${team.id}` })
  } catch (error) { console.error(error) } finally { saving.value = false }
}

onLoad(options => { if (options?.category === 'research') category.value = 'research' })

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

<style scoped>
.team-gap { display: grid; gap: 9px; padding: 10px; border: 1px solid var(--pub-line); border-radius: 12px; }
.gap-name { color: var(--pub-gold); font-weight: 680; }
</style>
