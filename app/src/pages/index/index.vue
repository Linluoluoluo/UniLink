<template>
  <view class="page ul-page home-page">
    <view class="ul-row home-top"><view class="brand"><text class="brand-mark">U</text><view><text class="brand-name">UniLink</text><text class="brand-copy">让校园里的相遇，更简单</text></view></view><button class="logout-link" @click="onLogout">退出登录 ↗</button></view>
    <view v-if="me" class="welcome-panel"><view><text class="ul-eyebrow">YOUR CAMPUS, YOUR PEOPLE</text><text class="welcome-title">你好，{{ me.nickname }} <text class="hello">☀</text></text><text class="welcome-copy">有些计划，和同频的人一起更有趣。</text><view class="profile-tags"><text class="school-tag">⌖ {{ me.schoolName || '未绑定学校' }}</text><text v-if="me.identity === 'alumni'" class="alumni-badge">🎓 校友</text><text v-else class="school-tag">在校生</text><text class="ul-tag" :class="me.authStatus === 'approved' ? 'ul-tag--green' : 'ul-tag--amber'">{{ me.authStatus === 'approved' ? '✓ 校园身份已认证' : '待认证' }}</text></view></view><view class="welcome-avatar" aria-hidden="true"><text>{{ nameInitial(me.nickname) }}</text><view class="avatar-dot">✓</view></view></view>
    <button class="ul-primary" @click="openActivities">我的活动与待办 →</button>
    <view class="home-grid">
      <view v-if="me?.identity === 'student'" class="ul-panel buddy-entry"><view class="entry-top"><text class="ul-eyebrow">FIND YOUR BUDDY</text><text class="entry-arrow">↗</text></view><text class="entry-title">今天，想和谁一起？</text><view class="entry-copy"><text>一顿饭、一场球、一段同行的路。</text><text>你的小计划，总有伙伴愿意加入。</text></view><view class="entry-icons"><text>🍜</text><text>🏸</text><text>📖</text><text>🚘</text></view><button class="ul-primary" @click="goBuddy">去找搭子 <text>→</text></button><text class="entry-note">只遇见本校伙伴 · 赴约留下靠谱记录</text></view>
      <PunctualityCard v-if="me?.authStatus === 'approved' && me.schoolId !== null" ref="punctualityCard" />
      <view class="ul-panel map-entry"><view class="entry-top"><text class="ul-eyebrow">CAMPUS MAP</text><text class="entry-arrow">↗</text></view><text class="entry-title">校园地图，写下一笔</text><view class="entry-copy"><text>标记常去的角落，或把想说的话封存成时间胶囊。</text><text>胶囊到约定那天解锁，7 天后随记忆淡出。</text></view><view class="entry-icons"><text>📍</text><text>⏳</text></view><button class="ul-primary" @click="goMap">打开地图 <text>→</text></button></view>
      <view class="ul-panel reunion-entry" :class="{ 'alumni-entry': me?.identity === 'alumni' }"><view class="entry-top"><text class="ul-eyebrow">BACK TO CAMPUS</text><text class="entry-arrow">↗</text></view><text class="entry-title">回母校看看</text><view class="entry-copy"><text>由校友发起的返校小聚，也可以欢迎在校生同行。</text></view><text v-if="me?.identity === 'alumni'" class="alumni-ribbon">🎓 校友专属 · 你可以发起回校局</text><button class="ul-primary" @click="goReunion">去看看回校局 <text>→</text></button></view>
      <view class="ul-panel treehole-entry"><view class="entry-top"><text class="ul-eyebrow">TREEHOLE</text><text class="entry-arrow">↗</text></view><text class="entry-title">有些话，只对树洞说</text><view class="entry-copy"><text>匿名发帖，抱抱彼此。前台不暴露真实身份，违规内容可举报处理。</text></view><view class="entry-icons"><text>🌙</text><text>🤗</text></view><button class="ul-primary" @click="goTreehole">打开树洞 <text>→</text></button></view>
      <view class="ul-panel chat-entry"><view class="entry-top"><text class="ul-eyebrow">PRIVATE CHAT</text><text class="entry-arrow">↗</text></view><text class="entry-title">和同学说一句</text><view class="entry-copy"><text>好友畅聊，非好友 24 小时内只发一条。</text><text>破冰卡帮你开口，拉黑后双方都不能发消息。</text></view><button class="ul-primary" @click="goChat">打开私聊 <text>→</text></button></view>
      <view class="ul-panel group-entry"><view class="entry-top"><text class="ul-eyebrow">GROUP</text><text class="entry-arrow">↗</text></view><text class="entry-title">把搭子拉进一个群</text><view class="entry-copy"><text>最多 50 人。30 天没人说话会折叠，发言后回到列表。</text></view><button class="ul-primary" @click="goGroup">打开群聊 <text>→</text></button></view>
      <view v-if="me?.identity === 'student'" class="ul-panel team-entry"><view class="entry-top"><text class="ul-eyebrow">RESEARCH TEAM</text><text class="entry-arrow">↗</text></view><text class="entry-title">组队科研竞赛</text><view class="entry-copy"><text>结构化缺口招募队友：缺一个会建模的？</text><text>按赛事聚合浏览，反向匹配缺你的队伍。</text></view><view class="entry-icons"><text>📊</text><text>🏆</text><text>🤝</text></view><button class="ul-primary" @click="goTeam">去找队友 <text>→</text></button></view>
    </view>
    <view class="ul-panel nickname-panel"><view><text class="ul-section-title">让大家记住你</text><text class="ul-subtitle">一个好记的昵称，是认识新朋友的开始。</text></view><view class="nickname-row"><input v-model="nicknameInput" class="ul-input" placeholder="输入你的新昵称"><button class="ul-secondary" :disabled="saving" @click="onSaveNickname">{{ saving ? '保存中…' : '保存昵称' }}</button></view></view>
    <text class="home-footnote">UniLink · 让每一次相遇，都从校园开始</text>
  </view>
</template>

<script setup lang="ts">
import { nextTick, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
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
</style>
