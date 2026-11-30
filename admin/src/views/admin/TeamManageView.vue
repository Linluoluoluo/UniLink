<template>
  <div class="manage-page review-page">
    <div class="manage-header">
      <div>
        <h1 class="manage-title">组队科研管理</h1>
        <p v-if="matchingStatus" class="row-note">
          {{ matchingStatus.available ? `智能匹配 · ${matchingStatus.policyName}` : matchingStatus.error || '已使用规则推荐' }}
        </p>
      </div>
      <div class="manage-toolbar">
        <el-select v-model="competitionId" placeholder="全部赛事" clearable class="competition-select">
          <el-option v-for="item in competitionOptions" :key="item" :label="item" :value="item" />
        </el-select>
        <SchoolScope v-model="schoolId" @change="reset" />
        <el-button :loading="loading" @click="load">刷新数据</el-button>
      </div>
    </div>
    <div class="metric-grid">
      <div class="metric-card"><span class="metric-icon">▦</span><div><p class="metric-label">所选学校 · 队伍总数</p><p class="metric-value">{{ total }}</p></div></div>
      <div class="metric-card"><span class="metric-icon green">↗</span><div><p class="metric-label">当前页 · 招募中</p><p class="metric-value">{{ recruitingCount }}</p></div></div>
      <div class="metric-card"><span class="metric-icon amber">◇</span><div><p class="metric-label">当前页 · 已下架</p><p class="metric-value">{{ hiddenCount }}</p></div></div>
    </div>
    <TeamInvitations :school-id="schoolId" /><div class="table-panel">
      <div class="table-heading"><h2>队伍列表</h2><span>仅展示所选学校 · 每页 20 条</span></div>
      <el-table v-loading="loading" :data="teams">
        <template #empty><el-empty :description="schoolId === null ? '选择学校后查看队伍' : '这个学校还没有队伍'" :image-size="85" /></template>
        <el-table-column label="队伍" min-width="240">
          <template #default="{ row }">
            <span class="row-title">{{ row.name }}</span>
            <span class="row-note">{{ row.intro || '暂无队伍介绍' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="类型 · 赛事/方向" min-width="150"><template #default="{ row }"><el-tag size="small" type="info">{{ row.category === 'research' ? '科研' : '竞赛' }} · {{ row.competitionName }}</el-tag></template></el-table-column>
        <el-table-column label="缺口" min-width="230">
          <template #default="{ row }">
            <div class="gap-cell">
              <el-tag v-for="gap in row.gaps" :key="gap.id" size="small" :type="gap.filled >= gap.count ? 'success' : 'warning'">{{ gap.tagName }} {{ gap.filled }}/{{ gap.count }}</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="人数 · 缺口" width="120">
          <template #default="{ row }"><span class="row-number">{{ row.memberCount }}</span> 人 · 缺 {{ row.openSlots }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }"><el-tag :type="row.hidden ? 'danger' : row.status === 'closed' ? 'info' : 'success'">{{ row.hidden ? '已下架' : teamStatus(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="155" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="detail(row)">详情</el-button>
            <el-button size="small" :type="row.hidden ? 'primary' : 'danger'" plain @click="moderate(row)">{{ row.hidden ? '恢复' : '下架' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="table-footer"><p>上下架操作需要填写原因，便于后续追溯。</p><el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="prev, pager, next" @current-change="load" /></div>
    </div>
    <el-drawer v-model="visible" title="队伍详情" class="review-drawer" size="min(610px, 100%)" destroy-on-close>
      <template v-if="current">
        <div class="dialog-heading"><h3>{{ current.name }}</h3><p>{{ current.competitionName }} · {{ teamStatus(current.status) }} · {{ current.memberCount }} 人 · 还缺 {{ current.openSlots }} 位</p></div>
        <p class="dialog-description">{{ current.intro || '暂无队伍介绍' }}</p>
        <el-alert v-if="current.moderationReason" :title="`管理原因：${current.moderationReason}`" type="info" :closable="false" />
        <h4 class="dialog-section">结构化缺口</h4>
        <el-table :data="current.gaps">
          <el-table-column prop="tagName" label="技能" />
          <el-table-column label="招募进度"><template #default="{ row }">{{ row.filled }} / {{ row.count }}</template></el-table-column>
          <el-table-column label="备注"><template #default="{ row }">{{ row.note || '—' }}</template></el-table-column>
        </el-table>
        <h4 class="dialog-section">队伍成员 · {{ current.members.length }} 人</h4>
        <el-table :data="current.members">
          <el-table-column prop="nickname" label="成员" />
          <el-table-column label="身份"><template #default="{ row }"><el-tag :type="row.owner ? 'primary' : 'info'">{{ row.owner ? '队长' : '队员' }}</el-tag></template></el-table-column>
        </el-table>
      </template>
    </el-drawer>
  </div>
</template>
<script setup lang="ts">
import TeamInvitations from '@/components/TeamInvitations.vue'
import { computed, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SchoolScope from '@/components/SchoolScope.vue'
import { getAdminTeam, getTeamMatchingStatus, listAdminTeams, moderateAdminTeam, teamStatus, type AdminTeam, type TeamMatchingStatus } from '@/api/team'

const schoolId = ref<number | null>(null)
const competitionId = ref('')
const teams = ref<AdminTeam[]>([])
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const current = ref<AdminTeam | null>(null)
const visible = ref(false)
const matchingStatus = ref<TeamMatchingStatus | null>(null)
let revision = 0

const competitionOptions = computed(() => [...new Set(teams.value.map(team => team.competitionName))])
const recruitingCount = computed(() => teams.value.filter(team => !team.hidden && team.status === 'recruiting').length)
const hiddenCount = computed(() => teams.value.filter(team => team.hidden).length)

function reset() { page.value = 1; current.value = null; visible.value = false; load() }
async function load() {
  void getTeamMatchingStatus()
    .then(status => { matchingStatus.value = status })
    .catch(error => { console.error(error) })
  if (schoolId.value === null) return
  const requestRevision = ++revision
  loading.value = true
  try {
    const result = await listAdminTeams(schoolId.value, page.value, competitionId.value)
    if (requestRevision === revision) { teams.value = result.items; total.value = result.total }
  } catch (error) { console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
async function detail(team: AdminTeam) {
  if (schoolId.value === null) return
  const selectedSchool = schoolId.value
  try {
    const result = await getAdminTeam(selectedSchool, team.id)
    if (schoolId.value === selectedSchool) { current.value = result; visible.value = true }
  } catch (error) { console.error(error) }
}
async function moderate(team: AdminTeam) {
  if (schoolId.value === null) return
  const selectedSchool = schoolId.value
  let reason: string
  try {
    const answer = await ElMessageBox.prompt(`请输入${team.hidden ? '恢复' : '下架'}原因`, team.name, { inputPattern: /\S/, inputErrorMessage: '请填写原因' })
    reason = answer.value
  } catch { return }
  try { await moderateAdminTeam(selectedSchool, team.id, !team.hidden, reason); ElMessage.success('已处理'); await load() }
  catch (error) { console.error(error) }
}
</script>
<style scoped>
@import './buddy-ui.css';
.competition-select { width: 170px; }
.gap-cell { display: flex; flex-wrap: wrap; gap: 6px; }
</style>
