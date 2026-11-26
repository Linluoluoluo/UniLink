<template>
  <view class="page ul-page home-page">
    <view class="ul-row home-top">
      <view class="brand"><text class="brand-mark">U</text><view><text class="brand-name">UniLink</text><text class="brand-copy">本校搭子与科研组队</text></view></view>
      <button class="logout-link" @click="onLogout">退出</button>
    </view>

    <CoreProductNav active="discover" :student="me?.identity !== 'alumni'" />

    <view v-if="me" class="explore-head">
      <button class="search-entry" @click="openQuickFind">
        <text class="search-symbol">⌕</text>
        <view><text class="search-title">今天想和同学一起做什么？</text><text class="search-copy">活动 · 时间 · 技能 · 地点</text></view>
        <text class="search-arrow">→</text>
      </button>
    </view>

    <view v-if="me" class="welcome-panel">
      <view><text class="ul-eyebrow">YOUR CAMPUS, YOUR PEOPLE</text><text class="welcome-title">{{ me.nickname }}，找到合适的人，一起把计划做成。</text><view class="profile-tags"><text class="school-tag">⌖ {{ me.schoolName || '未绑定学校' }}</text><text v-if="me.identity === 'alumni'" class="alumni-badge">🎓 校友</text><text v-else class="school-tag">在校生</text><text class="ul-tag ul-tag--green">✓ 已认证</text></view></view>
      <view class="welcome-avatar" aria-hidden="true"><text>{{ nameInitial(me.nickname) }}</text><view class="avatar-dot">✓</view></view>
    </view>

    <view v-if="me?.identity === 'student'" class="priority-grid">
      <view class="priority-card buddy-priority">
        <view class="priority-top"><text class="priority-icon">◎</text><text class="ul-tag ul-tag--green">轻量活动</text></view>
        <text class="priority-kicker">FIND A BUDDY</text>
        <text class="priority-title">找搭子</text>
        <text class="priority-copy">吃饭、运动、自习或出行，按时间和人数快速加入。</text>
        <view class="priority-meta"><text>日期筛选</text><text>同校认证</text><text>赴约记录</text></view>
        <button class="priority-action" @click="goBuddy">浏览正在招募的活动 <text>→</text></button>
      </view>
      <view class="priority-card team-priority">
        <view class="priority-top"><text class="priority-icon">◇</text><text class="ul-tag">岗位制组队</text></view>
        <text class="priority-kicker">BUILD A TEAM</text>
        <text class="priority-title">科研竞赛组队</text>
        <text class="priority-copy">按技能、职责、投入时间和空缺岗位寻找长期队友。</text>
        <view class="priority-meta"><text>技能匹配</text><text>岗位名额</text><text>邀请确认</text></view>
        <button class="priority-action" @click="goTeam">查看缺人的队伍 <text>→</text></button>
      </view>
    </view>

    <view v-else class="priority-card alumni-priority">
      <text class="priority-kicker">BACK TO CAMPUS</text><text class="priority-title">组队回校</text><text class="priority-copy">发起回校小聚，或参加欢迎校友的校园活动。</text><button class="priority-action" @click="goReunion">查看回校局 →</button>
    </view>

    <view class="task-strip" @click="openActivities"><view><text class="task-label">我的活动与待办</text><text class="task-copy">活动变更、岗位邀请和赴约反馈都集中在这里</text></view><text class="task-arrow">→</text></view>

    <view class="section-heading"><view><text class="ul-eyebrow">MORE ON CAMPUS</text><text class="ul-section-title">校园里的其他入口</text></view></view>
    <view class="secondary-grid">
      <button class="secondary-entry map-secondary" @click="goMap"><text class="secondary-icon">⌖</text><view><text>地图与胶囊</text><text>发现附近故事</text></view><text>→</text></button>
      <button class="secondary-entry" @click="goTreehole"><text class="secondary-icon">☾</text><view><text>树洞</text><text>匿名表达与抱抱</text></view><text>→</text></button>
      <button class="secondary-entry" @click="goChat"><text class="secondary-icon">◌</text><view><text>私聊与好友</text><text>从咨询到持续联系</text></view><text>→</text></button>
      <button class="secondary-entry" @click="goGroup"><text class="secondary-icon">♧</text><view><text>群聊</text><text>活动结束后继续同行</text></view><text>→</text></button>
    </view>

    <PunctualityCard v-if="me?.authStatus === 'approved' && me.schoolId !== null" ref="punctualityCard" />

    <view class="ul-panel nickname-panel"><view><text class="ul-section-title">个人展示昵称</text><text class="ul-subtitle">实名只用于后台核验，前台始终展示昵称。</text></view><view class="nickname-row"><input v-model="nicknameInput" class="ul-input" placeholder="输入你的新昵称"><button class="ul-secondary" :disabled="saving" @click="onSaveNickname">{{ saving ? '保存中…' : '保存' }}</button></view></view>
    <text class="home-footnote">UniLink · 先找到同伴，再一起出发</text>
  </view>
</template>

<script setup lang="ts">
import { nextTick, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import CoreProductNav from '@/components/CoreProductNav.vue'
import PunctualityCard from '@/components/PunctualityCard.vue'
import { nameInitial } from '@/api/buddy'
import { useUserStore } from '@/stores/user'
import { getToken } from '@/utils/request'

const store = useUserStore()
const me = ref(store.me)
const nicknameInput = ref('')
const saving = ref(false)
const punctualityCard = ref<InstanceType<typeof PunctualityCard> | null>(null)
function openActivities() { uni.navigateTo({ url: '/pages/activity/list' }) }
function goBuddy() { uni.navigateTo({ url: '/pages/buddy/list' }) }
function goMap() { uni.navigateTo({ url: '/pages/map/list' }) }
function goReunion() { uni.navigateTo({ url: '/pages/reunion/list' }) }
function goTreehole() { uni.navigateTo({ url: '/pages/treehole/list' }) }
function goChat() { uni.navigateTo({ url: '/pages/chat/list' }) }
function goGroup() { uni.navigateTo({ url: '/pages/group/list' }) }
function goTeam() { uni.navigateTo({ url: '/pages/team/list' }) }
function openQuickFind() {
  const options = me.value?.identity === 'alumni'
    ? ['回校局', '校园地图', '时间胶囊']
    : ['找搭子', '科研竞赛组队', '校园地图']
  uni.showActionSheet({
    itemList: options,
    success: result => {
      if (me.value?.identity === 'alumni') {
        if (result.tapIndex === 0) goReunion()
        else goMap()
        return
      }
      if (result.tapIndex === 0) goBuddy()
      else if (result.tapIndex === 1) goTeam()
      else goMap()
    },
  })
}

async function ensureAuthed() {
  if (!getToken()) {
    uni.reLaunch({ url: '/pages/auth/login' })
    return
  }
  try {
    const user = await store.fetchMe()
    if (user.authStatus !== 'approved') {
      uni.reLaunch({ url: '/pages/auth/guide' })
      return
    }
    me.value = user
    nicknameInput.value = user.nickname
    await nextTick()
    await punctualityCard.value?.refresh()
  } catch (e) {
    console.error(e)
  }
}

async function onSaveNickname() {
  if (!nicknameInput.value.trim()) {
    uni.showToast({ title: '昵称不能为空', icon: 'none' })
    return
  }
  saving.value = true
  try {
    await store.updateMeNickname(nicknameInput.value.trim())
    me.value = store.me
    uni.showToast({ title: '已保存', icon: 'none' })
  } catch (e) {
    console.error(e)
  } finally {
    saving.value = false
  }
}

function onLogout() {
  store.logout()
  uni.reLaunch({ url: '/pages/auth/login' })
}

onShow(ensureAuthed)
</script>

<style scoped>
@import '../buddy/buddy-ui.css';
.page.ul-page.home-page { max-width: 1020px; }.home-top { margin-bottom: 5px; }.brand { display: flex; align-items: center; gap: 11px; }.brand-mark { display: flex; align-items: center; justify-content: center; width: 38px; height: 38px; border-radius: 13px; background: #4c5ff5; color: #fff; font-size: 23px; font-weight: 800; }.brand-name { display: block; font-size: 19px; font-weight: 750; letter-spacing: -.4px; }.brand-copy { display: block; color: #7e8ba0; font-size: 10px; }.logout-link { margin: 0; padding: 8px 0 8px 12px; background: transparent; color: #98a1b6; font-size: 11px; line-height: 1.5; }.logout-link::after { border: none; }
.welcome-panel { display: flex; align-items: center; justify-content: space-between; gap: 28px; padding: 34px 38px; border-radius: 24px; background: linear-gradient(115deg, #edf0ff, #e8edff 70%, #eaf5fa); }.welcome-panel > view:first-child { min-width: 0; }.welcome-title { display: block; margin-top: 14px; font-size: 32px; font-weight: 750; color: #354174; line-height: 1.4; overflow-wrap: anywhere; }.hello { font-size: 24px; color: #eab457; }.welcome-copy { display: block; margin-top: 12px; color: #687ba3; font-size: 13px; }.profile-tags { display: flex; flex-wrap: wrap; gap: 9px; align-items: center; margin-top: 24px; }.school-tag { padding: 4px 9px; border-radius: 7px; background: rgba(255,255,255,.65); color: #687ba2; font-size: 11px; }.welcome-avatar { position: relative; display: flex; align-items: center; justify-content: center; width: 112px; height: 112px; flex-shrink: 0; border: 7px solid rgba(255,255,255,.8); border-radius: 35px; background: #d9dfff; color: #6978c6; font-size: 45px; font-weight: 700; transform: rotate(7deg); }.avatar-dot { position: absolute; right: -9px; bottom: -7px; width: 28px; height: 28px; text-align: center; line-height: 28px; background: #7cc2a1; color: #fff; border: 4px solid #edf1ff; border-radius: 50%; font-size: 14px; }
.home-grid { display: grid; grid-template-columns: minmax(0, .9fr) minmax(0, 1.1fr); gap: 22px; }.home-grid > :only-child { grid-column: 1 / -1; }.map-entry, .reunion-entry, .treehole-entry, .chat-entry, .group-entry, .team-entry { grid-column: 1 / -1; display: flex; flex-direction: column; }.map-entry .ul-primary, .reunion-entry .ul-primary, .treehole-entry .ul-primary, .chat-entry .ul-primary, .group-entry .ul-primary, .team-entry .ul-primary { margin-top: 18px; }.treehole-entry { background: linear-gradient(115deg, #262c56, #313a75 65%, #1d2347); border-color: #3a4378; }.treehole-entry .ul-eyebrow, .treehole-entry .entry-title { color: #e9ecff; }.treehole-entry .entry-arrow { color: #8f9ac4; }.treehole-entry .entry-copy { color: #a7b0d8; }.treehole-entry .entry-icons text { background: #2b3160; }.buddy-entry { display: flex; flex-direction: column; background: #fff; padding: 27px 28px; }.entry-top { display: flex; justify-content: space-between; align-items: center; }.entry-arrow { color: #a1ace3; font-size: 25px; }.entry-title { display: block; margin-top: 7px; color: #354063; font-size: 22px; font-weight: 700; }.entry-copy { display: block; margin-top: 11px; color: #76859c; font-size: 12px; line-height: 1.9; }.entry-copy text { display: block; }.entry-icons { display: flex; gap: 10px; margin: 23px 0; }.entry-icons text { display: flex; align-items: center; justify-content: center; width: 43px; height: 43px; background: #f7f8fc; border-radius: 13px; font-size: 24px; }.buddy-entry .ul-primary { margin-top: auto; }.entry-note { text-align: center; margin-top: 12px; font-size: 10px; color: #aab1c0; }
.reunion-entry.alumni-entry { background: linear-gradient(115deg, #fffaf0, #fff4dd 70%, #fff0d6); border-color: #f3e3c0; }.alumni-ribbon { display: inline-flex; align-self: flex-start; gap: 5px; margin-top: 14px; padding: 5px 12px; border-radius: 999px; background: #ffe9b8; color: #9a6d1c; font-size: 11px; font-weight: 600; }.alumni-badge { display: inline-flex; align-items: center; gap: 5px; padding: 4px 10px; border-radius: 7px; background: linear-gradient(115deg, #fff3d6, #ffe9b8); color: #a97725; font-size: 11px; font-weight: 700; }
.nickname-panel { display: flex; align-items: center; justify-content: space-between; gap: 30px; }.nickname-panel .ul-subtitle { font-size: 12px; }.nickname-row { display: flex; gap: 10px; width: 47%; min-width: 0; }.nickname-row .ul-input { flex: 1; min-width: 0; }.nickname-row .ul-secondary { flex-shrink: 0; padding: 0 16px; font-size: 12px; }.home-footnote { text-align: center; color: #b0b8c9; font-size: 10px; }
@media (max-width: 720px) { .home-grid { grid-template-columns: minmax(0, 1fr); }.nickname-panel { flex-direction: column; align-items: stretch; gap: 18px; }.nickname-row { width: 100%; } }
@media (max-width: 600px) { .welcome-panel { padding: 28px 23px; }.welcome-title { font-size: 26px; }.welcome-panel .ul-eyebrow { font-size: 9px; letter-spacing: 1px; }.welcome-avatar { width: 70px; height: 70px; font-size: 29px; border-radius: 24px; border-width: 5px; }.welcome-copy { font-size: 12px; }.profile-tags { margin-top: 18px; }.welcome-panel { gap: 10px; }.buddy-entry { padding: 25px; }.brand-copy { font-size: 9px; }.logout-link { font-size: 10px; }.welcome-avatar { display: none; } }

/* Campus Atlas · vibrant home */
.brand-mark { background: linear-gradient(145deg, var(--ul-primary, #247258), #3e9271 58%, var(--ul-coral, #eb745f)); box-shadow: 0 8px 18px rgba(36, 114, 88, .18); }
.brand-name { color: var(--ul-text, #17251e); }
.brand-copy { color: var(--ul-text-soft, #627168); }
.logout-link { color: #809087; }
.welcome-panel { position: relative; overflow: hidden; background: linear-gradient(125deg, var(--ul-primary-soft, #dcefe4) 0 62%, var(--ul-sun-soft, #fff0c9)); box-shadow: inset 0 0 0 1px rgba(36, 114, 88, .06); }
.welcome-panel::after { content: ''; position: absolute; right: -38px; top: -48px; width: 160px; height: 160px; border-radius: 50%; background: rgba(77, 131, 209, .1); }
.welcome-title { color: #205b47; }
.welcome-copy { color: #557267; }
.school-tag { color: #4f6f62; background: rgba(255,255,255,.72); }
.welcome-avatar { z-index: 1; color: #fff; background: linear-gradient(145deg, var(--ul-coral, #eb745f), var(--ul-sun, #e8ad3f)); border-color: rgba(255,255,255,.82); box-shadow: 0 15px 30px rgba(65, 94, 79, .12); }
.avatar-dot { background: var(--ul-blue, #4d83d1); border-color: #f1f5ec; }
.home-grid { gap: 18px; }
.home-grid > .ul-panel { position: relative; overflow: hidden; transition: transform .2s ease, box-shadow .2s ease; }
.home-grid > .ul-panel::before { content: ''; position: absolute; top: 22px; bottom: 22px; left: 0; width: 4px; border-radius: 0 4px 4px 0; background: var(--ul-primary, #247258); }
.map-entry { order: -20; min-height: 210px; justify-content: center; background: linear-gradient(125deg, var(--ul-blue-soft, #e2ebfb), #f7fbff 60%, var(--ul-primary-soft, #dcefe4)); }
.map-entry::before { background: var(--ul-blue, #4d83d1) !important; }
.map-entry .ul-primary { background: var(--ul-blue, #4d83d1); box-shadow: 0 7px 18px rgba(77, 131, 209, .18); }
.buddy-entry::before, .chat-entry::before { background: var(--ul-coral, #eb745f) !important; }
.buddy-entry .ul-primary, .chat-entry .ul-primary { background: var(--ul-coral, #eb745f); box-shadow: 0 7px 18px rgba(235, 116, 95, .18); }
.reunion-entry::before { background: var(--ul-sun, #e8ad3f) !important; }
.reunion-entry .ul-primary { background: #c68d27; box-shadow: 0 7px 18px rgba(198, 141, 39, .17); }
.team-entry::before { background: var(--ul-blue, #4d83d1) !important; }
.team-entry .ul-primary { background: var(--ul-blue, #4d83d1); box-shadow: 0 7px 18px rgba(77, 131, 209, .18); }
.group-entry::before { background: #6bb493 !important; }
.treehole-entry { background: linear-gradient(125deg, #173b36, #244f52 62%, #263b57); border-color: #335d57; }
.treehole-entry::before { background: var(--ul-coral, #eb745f) !important; }
.treehole-entry .ul-primary { background: var(--ul-coral, #eb745f); box-shadow: 0 7px 18px rgba(235, 116, 95, .2); }
.entry-arrow { color: var(--ul-primary, #247258); }
.entry-title { color: #2f463a; }
.entry-copy { color: #687b71; }
.entry-icons text { background: var(--ul-surface-soft, #f0f4f0); }
.map-entry .entry-icons text { background: rgba(255,255,255,.72); }
.nickname-panel { border-top: 3px solid var(--ul-primary, #247258); }
.home-footnote { color: #8d9a93; }
@media (hover: hover) { .home-grid > .ul-panel:hover { transform: translateY(-2px); box-shadow: 0 15px 38px rgba(35, 79, 59, .09); } }
@media (max-width: 600px) { .map-entry { min-height: 0; }.home-grid > .ul-panel::before { top: 18px; bottom: 18px; } }

/* Conversion-led discovery home */
.home-page { gap: 20px; }
.explore-head { display: flex; flex-direction: column; gap: 14px; }
.search-entry { display: grid; grid-template-columns: auto 1fr auto; align-items: center; gap: 14px; width: min(100%, 720px); min-height: 66px; margin: 0 auto; padding: 10px 17px; text-align: left; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 999px; color: var(--ul-text, #17251e); background: #fff; box-shadow: 0 10px 28px rgba(31, 69, 52, .08); }
.search-entry::after { border: 0; }
.search-symbol { display: grid; place-items: center; width: 38px; height: 38px; border-radius: 50%; color: #fff; background: var(--ul-coral, #eb745f); font-size: 20px; }
.search-entry view { min-width: 0; }
.search-title, .search-copy { display: block; }
.search-title { font-size: 14px; font-weight: 650; }
.search-copy { margin-top: 2px; color: var(--ul-text-soft, #627168); font-size: 11px; }
.search-arrow { color: var(--ul-primary, #247258); font-size: 20px; }
.welcome-panel { min-height: 148px; padding: 28px 32px; }
.welcome-title { max-width: 700px; margin-top: 10px; font-size: 27px; }
.profile-tags { margin-top: 18px; }
.welcome-avatar { width: 86px; height: 86px; border-width: 6px; border-radius: 28px; font-size: 34px; }
.priority-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.priority-card { position: relative; display: flex; flex-direction: column; min-width: 0; min-height: 340px; padding: 28px; overflow: hidden; border-radius: 24px; color: #fff; box-shadow: 0 18px 42px rgba(29, 62, 49, .13); }
.buddy-priority { background: linear-gradient(145deg, #215f4a, #2d8061 62%, #3a8e70); }
.team-priority { background: linear-gradient(145deg, #2f4f77, #416a9a 62%, #537bb0); }
.alumni-priority { min-height: 230px; background: linear-gradient(145deg, #8b6224, #b17f30 62%, #c59342); }
.priority-card::after { content: ''; position: absolute; right: -70px; top: -70px; width: 210px; height: 210px; border-radius: 50%; background: rgba(255,255,255,.08); }
.priority-top { z-index: 1; display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.priority-icon { display: grid; place-items: center; width: 44px; height: 44px; border-radius: 15px; color: #fff; background: rgba(255,255,255,.14); font-size: 24px; }
.priority-card .ul-tag { color: rgba(255,255,255,.88); background: rgba(255,255,255,.12); }
.priority-kicker { display: block; margin-top: 28px; color: rgba(255,255,255,.64); font-size: 10px; letter-spacing: 1.7px; }
.priority-title { display: block; margin-top: 7px; font-size: 28px; font-weight: 750; }
.priority-copy { display: block; margin-top: 10px; color: rgba(255,255,255,.78); font-size: 13px; line-height: 1.75; }
.priority-meta { display: flex; flex-wrap: wrap; gap: 7px; margin-top: 18px; }
.priority-meta text { padding: 4px 8px; border-radius: 999px; color: rgba(255,255,255,.78); background: rgba(255,255,255,.1); font-size: 10px; }
.priority-action { z-index: 1; min-height: 46px; margin: auto 0 0; color: #204b3b; background: #fff; border-radius: 13px; font-size: 13px; font-weight: 650; }
.team-priority .priority-action { color: #315274; }
.alumni-priority .priority-action { align-self: flex-start; min-width: 220px; color: #7b551f; }
.priority-action::after { border: 0; }
.task-strip { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 18px 22px; border: 1px solid #ecd9b5; border-radius: 17px; background: linear-gradient(105deg, #fff8e8, #fffdf7); box-shadow: 0 9px 24px rgba(116, 84, 31, .055); }
.task-label, .task-copy { display: block; }
.task-label { color: #604817; font-size: 15px; font-weight: 650; }
.task-copy { margin-top: 3px; color: #8a744b; font-size: 11px; }
.task-arrow { color: #a0701e; font-size: 22px; }
.section-heading { display: flex; justify-content: space-between; align-items: flex-end; margin-top: 4px; }
.secondary-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.secondary-entry { display: grid; grid-template-columns: auto 1fr auto; align-items: center; gap: 12px; min-height: 82px; margin: 0; padding: 14px 17px; text-align: left; color: var(--ul-text, #17251e); background: #fff; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 16px; }
.secondary-entry::after { border: 0; }
.secondary-entry view { min-width: 0; }
.secondary-entry view text { display: block; }
.secondary-entry view text:first-child { font-size: 14px; font-weight: 650; }
.secondary-entry view text:last-child { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 10px; }
.secondary-icon { display: grid; place-items: center; width: 40px; height: 40px; border-radius: 13px; color: var(--ul-primary, #247258); background: var(--ul-primary-soft, #dcefe4); font-size: 20px; }
.map-secondary .secondary-icon { color: var(--ul-blue, #4d83d1); background: var(--ul-blue-soft, #e2ebfb); }
.nickname-panel { border-top: 0; box-shadow: none; }

@media (hover: hover) {
  .priority-card, .secondary-entry, .task-strip, .search-entry { transition: transform .2s ease, box-shadow .2s ease; }
  .priority-card:hover, .secondary-entry:hover, .task-strip:hover, .search-entry:hover { transform: translateY(-2px); box-shadow: 0 18px 42px rgba(29, 62, 49, .12); }
}

@media (max-width: 720px) {
  .priority-grid, .secondary-grid { grid-template-columns: minmax(0, 1fr); }
  .priority-card { min-height: 310px; }
}

@media (max-width: 600px) {
  .home-page { gap: 16px; }
  .search-entry { min-height: 60px; padding: 8px 13px; border-radius: 18px; }
  .search-symbol { width: 34px; height: 34px; }
  .welcome-panel { min-height: 0; padding: 23px 21px; }
  .welcome-title { font-size: 22px; }
  .priority-card { min-height: 290px; padding: 23px; border-radius: 20px; }
  .priority-title { font-size: 25px; }
  .task-strip { align-items: flex-start; padding: 16px; }
  .nickname-panel { padding: 18px; }
}
</style>
