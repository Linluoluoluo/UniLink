<template>
  <div class="manage-page review-page">
    <div class="manage-header">
      <div><h1 class="manage-title">校园资讯</h1></div>
      <div class="manage-toolbar">
        <SchoolScope v-model="schoolId" @change="reset" />
        <el-button :loading="loading" @click="load">刷新数据</el-button>
        <el-button type="primary" :disabled="schoolId === null" @click="openCreate">发布资讯</el-button>
      </div>
    </div>
    <div class="metric-grid">
      <div class="metric-card"><span class="metric-icon">▣</span><div><p class="metric-label">资讯总数</p><p class="metric-value">{{ total }}</p></div></div>
      <div class="metric-card"><span class="metric-icon amber">↑</span><div><p class="metric-label">当前页 · 置顶</p><p class="metric-value">{{ items.filter(item => item.pinned).length }}</p></div></div>
      <div class="metric-card"><span class="metric-icon green">★</span><div><p class="metric-label">当前页 · 收藏总数</p><p class="metric-value">{{ items.reduce((sum, item) => sum + item.favoriteCount, 0) }}</p></div></div>
    </div>
    <div class="table-panel">
      <div class="table-heading">
        <div class="info-filter">
          <h2>资讯列表</h2>
          <el-radio-group v-model="category" size="small" @change="reset">
            <el-radio-button value="">全部</el-radio-button>
            <el-radio-button v-for="option in infoCategoryOptions" :key="option.value" :value="option.value">{{ option.label }}</el-radio-button>
          </el-radio-group>
          <el-input v-model="keyword" size="small" clearable placeholder="搜索标题 / 来源" class="info-search" @change="reset" />
        </div>
        <span>仅展示所选学校 · 前台按置顶、发布时间倒序</span>
      </div>
      <el-table v-loading="loading" :data="items">
        <template #empty><el-empty :description="schoolId === null ? '选择学校后查看资讯' : '暂无资讯'" :image-size="85" /></template>
        <el-table-column label="分类" width="86"><template #default="{ row }"><el-tag :type="tagType(row.category)">{{ infoCategoryLabel(row.category) }}</el-tag></template></el-table-column>
        <el-table-column label="标题" min-width="240"><template #default="{ row }"><div class="row-title">{{ row.title }}</div><div class="row-note">{{ row.source }}</div></template></el-table-column>
        <el-table-column label="活动时间 / 地点" min-width="170"><template #default="{ row }"><div>{{ row.eventTime ? formatTime(row.eventTime) : '—' }}</div><div class="row-note">{{ row.locationText || '—' }}</div></template></el-table-column>
        <el-table-column label="收藏" width="70"><template #default="{ row }"><span class="row-number">{{ row.favoriteCount }}</span></template></el-table-column>
        <el-table-column label="状态" width="120"><template #default="{ row }"><el-tag v-if="row.pinned" type="danger" class="status-tag">置顶</el-tag><el-tag :type="row.hidden ? 'info' : 'success'">{{ row.hidden ? '已下架' : '展示中' }}</el-tag></template></el-table-column>
        <el-table-column label="发布时间" width="160"><template #default="{ row }">{{ formatTime(row.publishedAt) }}</template></el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" @click="toggleHidden(row)">{{ row.hidden ? '上架' : '下架' }}</el-button>
            <el-button size="small" type="danger" plain @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="table-footer"><p>下架后前台立即不可见，收藏记录保留；删除会同时清理收藏记录。</p><el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="prev, pager, next" @current-change="load" /></div>
    </div>

    <el-drawer v-model="editing" :title="editId ? '编辑资讯' : '发布资讯'" class="review-drawer" size="min(560px, 100%)" destroy-on-close>
      <el-form label-position="top">
        <el-form-item label="分类" required>
          <el-radio-group v-model="form.category"><el-radio-button v-for="option in infoCategoryOptions" :key="option.value" :value="option.value">{{ option.label }}</el-radio-button></el-radio-group>
        </el-form-item>
        <el-form-item label="来源单位" required><el-input v-model="form.source" maxlength="64" placeholder="例如：教务处 / 计算机科学与技术学院" /></el-form-item>
        <el-form-item label="标题" required><el-input v-model="form.title" maxlength="120" show-word-limit /></el-form-item>
        <el-form-item label="正文"><el-input v-model="form.content" type="textarea" :rows="6" maxlength="5000" show-word-limit /></el-form-item>
        <el-form-item label="活动 / 生效时间（北京时间，可选）"><el-date-picker v-model="form.eventTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" placeholder="选择时间" /></el-form-item>
        <el-form-item label="地点（可选）"><el-input v-model="form.locationText" maxlength="120" placeholder="例如：思源学堂" /></el-form-item>
        <el-form-item label="原文链接（可选）"><el-input v-model="form.link" maxlength="500" placeholder="https://" /></el-form-item>
        <el-form-item><el-checkbox v-model="form.pinned">置顶</el-checkbox><el-checkbox v-model="form.hidden">暂不展示（下架）</el-checkbox></el-form-item>
      </el-form>
      <template #footer><el-button @click="editing = false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存</el-button></template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SchoolScope from '@/components/SchoolScope.vue'
import { createInfo, deleteInfo, infoCategoryLabel, infoCategoryOptions, listAdminInfo, updateInfo, type InfoCategory, type InfoItem, type InfoSave } from '@/api/info'

const schoolId = ref<number | null>(null)
const items = ref<InfoItem[]>([])
const total = ref(0)
const page = ref(1)
const category = ref('')
const keyword = ref('')
const loading = ref(false)
const editing = ref(false)
const saving = ref(false)
const editId = ref('')
const form = reactive({ category: 'academic' as InfoCategory, source: '', title: '', content: '', link: '', locationText: '', eventTime: null as string | null, pinned: false, hidden: false })
let revision = 0

function tagType(value: string) {
  return value === 'academic' ? 'primary' : value === 'lecture' ? 'success' : value === 'job' ? 'warning' : 'info'
}
function formatTime(value: string) { return value ? value.replace('T', ' ').slice(0, 16) : '—' }
function reset() { page.value = 1; load() }

async function load() {
  if (schoolId.value === null) return
  const requestRevision = ++revision
  loading.value = true
  try {
    const result = await listAdminInfo(schoolId.value, category.value, keyword.value.trim(), page.value)
    if (requestRevision !== revision) return
    items.value = result.items
    total.value = Number(result.total)
  } catch (error) { console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}

function fill(item?: InfoItem) {
  form.category = item?.category ?? 'academic'
  form.source = item?.source ?? ''
  form.title = item?.title ?? ''
  form.content = item?.content ?? ''
  form.link = item?.link ?? ''
  form.locationText = item?.locationText ?? ''
  form.eventTime = item?.eventTime ?? null
  form.pinned = item?.pinned ?? false
  form.hidden = item?.hidden ?? false
}
function openCreate() { editId.value = ''; fill(); editing.value = true }
function openEdit(item: InfoItem) { editId.value = item.id; fill(item); editing.value = true }

function payload(overrides: Partial<InfoSave> = {}): InfoSave | null {
  if (schoolId.value === null) return null
  return { schoolId: schoolId.value, ...form, source: form.source.trim(), title: form.title.trim(), ...overrides }
}

async function save() {
  const data = payload()
  if (!data) return
  if (!data.source || !data.title) { ElMessage.warning('请填写来源单位和标题'); return }
  saving.value = true
  try {
    if (editId.value) await updateInfo(editId.value, data)
    else await createInfo(data)
    ElMessage.success(editId.value ? '资讯已更新' : '资讯已发布，前台立即可见')
    editing.value = false
    await load()
  } catch (error) { console.error(error) }
  finally { saving.value = false }
}

async function toggleHidden(item: InfoItem) {
  fill(item)
  const data = payload({ hidden: !item.hidden })
  if (!data) return
  try {
    await updateInfo(item.id, data)
    ElMessage.success(item.hidden ? '已重新上架' : '已下架')
    await load()
  } catch (error) { console.error(error) }
}

async function remove(item: InfoItem) {
  if (schoolId.value === null) return
  try {
    await ElMessageBox.confirm(`确定删除「${item.title}」？删除后不可恢复。`, '删除资讯', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' })
  } catch { return }
  try {
    await deleteInfo(item.id, schoolId.value)
    ElMessage.success('已删除')
    await load()
  } catch (error) { console.error(error) }
}
</script>

<style scoped>
@import './buddy-ui.css';
.info-filter { display: flex; flex-wrap: wrap; align-items: center; gap: 14px; }
.info-filter h2 { margin: 0; }
.info-search { width: 190px; }
.status-tag { margin-right: 6px; }
</style>
