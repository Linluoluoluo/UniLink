<template>
  <div class="manage-page">
    <div class="manage-header"><div><p class="manage-eyebrow">CAMPUS OPERATIONS / RELIABILITY</p><h1 class="manage-title">靠谱值与赴约记录</h1><p class="manage-subtitle">记录如约而至，也给偶尔的缺席留一点余地。</p></div><div class="manage-toolbar"><SchoolScope v-model="schoolId" @change="reset" /><el-button :loading="loading" @click="load">刷新数据</el-button></div></div>
    <div class="metric-grid"><div class="metric-card"><span class="metric-icon">✦</span><div><p class="metric-label">靠谱置顶门槛</p><p class="metric-value">10 <small>分</small></p><div class="metric-description">达到门槛，搭子帖优先展示</div></div></div><div class="metric-card"><span class="metric-icon green">◇</span><div><p class="metric-label">每月请假豁免</p><p class="metric-value">1 <small>次</small></p><div class="metric-description">旧版豁免历史保留，新报告先核实</div></div></div><div class="metric-card"><span class="metric-icon amber">✓</span><div><p class="metric-label">赴约记录</p><p class="metric-value trace-value">可追溯</p><div class="metric-description">保留每次标记人与判定结果</div></div></div></div>
    <div class="rule-note"><span>◇</span><p>靠谱值 = 赴约次数 − 缺席次数，最低为 0。每个活动每名成员只结算一次；情况报告经核实后生效，有异议可申诉，更正保留处理历史。</p></div>
    <AttendanceReview :school-id="schoolId" /><div class="table-panel">
      <el-tabs v-model="tab" @tab-change="reset">
        <el-tab-pane label="成员靠谱值" name="users">
          <el-table v-loading="loading" :data="users">
            <template #empty><el-empty description="暂无成员靠谱值数据" :image-size="85" /></template>
            <el-table-column label="成员" min-width="150"><template #default="{ row }"><div class="person"><span class="person-avatar">{{ Array.from(row.nickname)[0] }}</span><span class="row-title">{{ row.nickname }}</span></div></template></el-table-column>
            <el-table-column label="赴约次数" min-width="110"><template #default="{ row }"><span class="row-number">{{ row.successCount }}</span> 次</template></el-table-column>
            <el-table-column prop="noShowCount" label="缺席次数" min-width="100" />
            <el-table-column label="靠谱值" min-width="140"><template #default="{ row }"><span class="score-value">{{ row.score }}</span><el-tag v-if="row.score >= 10" class="pinned-tag" type="success">靠谱置顶</el-tag></template></el-table-column>
            <el-table-column label="本月豁免" min-width="110"><template #default="{ row }"><el-tag :type="row.exemptAvailable ? 'success' : 'info'">{{ row.exemptAvailable ? '1 次可用' : '已使用' }}</el-tag></template></el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="赴约判定记录" name="records">
          <el-table v-loading="loading" :data="records">
            <template #empty><el-empty description="还没有赴约判定记录" :image-size="85" /></template>
            <el-table-column prop="title" label="搭子局" min-width="210" />
            <el-table-column prop="nickname" label="被评价人" min-width="110" />
            <el-table-column label="结果" width="120"><template #default="{ row }"><el-tag :type="row.result === 'attended' ? 'success' : row.result === 'no_show' ? 'danger' : row.result === 'exempt' ? 'warning' : 'info'">{{ resultLabel(row.result) }}</el-tag></template></el-table-column>
            <el-table-column label="更新时间 · 北京时间" width="190"><template #default="{ row }">{{ row.updatedAt.replace('T', ' ').slice(0, 19) }}</template></el-table-column>
            <el-table-column label="标记明细" width="120"><template #default="{ row }"><el-button size="small" @click="audit(row.postId)">查看标记人</el-button></template></el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
      <div class="table-footer"><p>所选学校共 {{ total }} {{ tab === 'users' ? '名成员' : '条判定记录' }} · 每页 20 条</p><el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="prev, pager, next" @current-change="load" /></div>
    </div>
    <el-dialog v-model="auditVisible" title="活动赴约标记明细" width="min(700px, calc(100vw - 32px))">
      <el-table :data="votes">
        <el-table-column prop="targetNickname" label="被评价人" />
        <el-table-column prop="markerNickname" label="标记人" />
        <el-table-column label="标记"><template #default="{ row }"><el-tag :type="row.result === 'absent' ? 'danger' : 'success'">{{ row.result === 'absent' ? '缺席' : '赴约' }}</el-tag></template></el-table-column>
        <el-table-column label="时间（北京时间）" width="180"><template #default="{ row }">{{ row.createdAt.replace('T', ' ').slice(0, 19) }}</template></el-table-column>
      </el-table>
    </el-dialog>
  </div>
</template>
<script setup lang="ts">
import AttendanceReview from '@/components/AttendanceReview.vue'
import { ref } from 'vue'
import SchoolScope from '@/components/SchoolScope.vue'
import { listPunctualityUsers, listPunctualityRecords, getPunctualityVotes, resultLabel, type PunctualityUser, type PunctualityRecord, type PunctualityVote } from '@/api/buddy'
const schoolId = ref<number | null>(null), page = ref(1), total = ref(0), loading = ref(false), tab = ref('users')
const users = ref<PunctualityUser[]>([]), records = ref<PunctualityRecord[]>([])
const votes = ref<PunctualityVote[]>([]), auditVisible = ref(false)
let revision = 0
function reset() { page.value = 1; auditVisible.value = false; load() }
async function audit(postId: string) {
  if (schoolId.value === null) return
  const selectedSchool = schoolId.value
  try { const result = await getPunctualityVotes(selectedSchool, postId); if (schoolId.value === selectedSchool) { votes.value = result; auditVisible.value = true } }
  catch (error) { console.error(error) }
}
async function load() {
  if (schoolId.value === null) return
  const requestRevision = ++revision
  loading.value = true
  try {
    if (tab.value === 'users') {
      const result = await listPunctualityUsers(schoolId.value, page.value)
      if (requestRevision === revision) { users.value = result.items; total.value = result.total }
    } else {
      const result = await listPunctualityRecords(schoolId.value, page.value)
      if (requestRevision === revision) { records.value = result.items; total.value = result.total }
    }
  } catch (error) { console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
</script>
<style scoped>
@import './buddy-ui.css';
.metric-value small { color: #a6b0c2; font-size: 11px; font-weight: 400; }.trace-value { font-size: 21px; }.rule-note { display: flex; align-items: center; gap: 13px; margin-bottom: 22px; padding: 15px 20px; border: 1px solid #e3eafa; border-radius: 12px; background: #edf2fd; color: #8998b9; }.rule-note > span { font-size: 23px; }.rule-note p { margin: 0; font-size: 11px; line-height: 1.8; }.score-value { color: #6a7bdd; font-size: 18px; font-weight: 700; }.pinned-tag { margin-left: 10px; }.manage-page :deep(.el-tabs__header) { margin-bottom: 23px; }.manage-page :deep(.el-tabs__item) { font-size: 13px; }
</style>
