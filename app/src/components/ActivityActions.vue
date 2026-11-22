<template>
  <view class="ul-panel actions">
    <text class="ul-section-title">活动安排</text>
    <text class="ul-help">结束时间：{{ endTime.replace('T', ' ') }} · {{ labels[phase] || phase }}</text>
    <button class="ul-secondary" @click="myActivities">查看我的活动与待办</button>
    <template v-if="organizer && phase === 'recruiting'">
      <button class="ul-secondary" @click="editing = !editing">调整时间或地点</button>
      <view v-if="editing" class="fields">
        <text>开始时间</text><BusinessDateTime v-model="start" />
        <text>结束时间</text><BusinessDateTime v-model="end" />
        <text>新地点</text><input v-model="place" class="ul-input" maxlength="120">
        <text>确认截止时间，须早于原、新开始时间</text><BusinessDateTime v-model="deadline" />
        <input v-model="reason" class="ul-input" placeholder="调整原因" maxlength="300">
        <button class="ul-primary" :disabled="busy" @click="change">通知成员重新确认</button>
      </view>
      <view v-if="candidates.length" class="fields">
        <picker :range="candidates.map(m => m.nickname)" :value="target" @change="target = Number($event.detail.value)"><button class="ul-secondary">接任者：{{ candidates[target]?.nickname }}</button></picker>
        <BusinessDateTime v-model="transferDeadline" />
        <button class="ul-secondary" :disabled="busy" @click="transfer">邀请接任发起人</button>
      </view>
      <input v-model="cancelReason" class="ul-input" placeholder="取消原因" maxlength="300">
      <button class="ul-danger" :disabled="busy" @click="cancel">取消本次活动</button>
    </template>
  </view>
</template>
<script setup lang="ts">
import BusinessDateTime from '@/components/BusinessDateTime.vue'
import { computed, ref, watch } from 'vue'
import { cancelActivity, changeActivity, transferActivity } from '@/api/activity'
const props = defineProps<{ id: string; organizer: boolean; phase: string; startTime: string; endTime: string; location: string; members: { userId: string; nickname: string }[]; meId: string }>()
const emit = defineEmits<{ (event: 'updated'): void }>()
const labels: Record<string, string> = { recruiting: '招募中', ongoing: '进行中', ended: '已结束', cancelled: '已取消' }
const editing = ref(false), busy = ref(false), target = ref(0)
const start = ref(props.startTime), end = ref(props.endTime), place = ref(props.location), deadline = ref(''), reason = ref(''), cancelReason = ref(''), transferDeadline = ref('')
watch(() => [props.startTime, props.endTime, props.location], () => { start.value = props.startTime; end.value = props.endTime; place.value = props.location })
const candidates = computed(() => props.members.filter(m => m.userId !== props.meId))
function myActivities() { uni.navigateTo({ url: '/pages/activity/list' }) }
async function run(action: () => Promise<unknown>) { if (busy.value) return; busy.value = true; try { await action(); emit('updated'); uni.showToast({ title: '已更新', icon: 'success' }) } catch (e) { console.error(e) } finally { busy.value = false } }
function change() { run(() => changeActivity(props.id, { startTime: start.value, endTime: end.value, location: place.value, deadline: deadline.value, reason: reason.value })) }
function transfer() { const member = candidates.value[target.value]; if (member) run(() => transferActivity(props.id, member.userId, transferDeadline.value)) }
function cancel() { if (!cancelReason.value.trim()) return uni.showToast({ title: '请填写取消原因', icon: 'none' }); uni.showModal({ title: '取消活动', content: '取消后会通知全部成员，是否继续？', success: r => { if (r.confirm) run(() => cancelActivity(props.id, cancelReason.value)) } }) }
</script>
<style scoped>@import '../pages/buddy/buddy-ui.css';.actions,.fields{display:flex;flex-direction:column;gap:12px}.fields{padding:12px 0}.actions button{margin:0}</style>
