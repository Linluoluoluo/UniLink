<template>
  <view v-if="chat.cardUserId" class="card-mask" @click="close">
    <view class="card-sheet" role="dialog" aria-label="同学名片" @click.stop>
      <view v-if="card" class="card-body">
        <view class="card-head">
          <UserAvatar :nickname="card.nickname" :avatar="card.avatar" :size="64" />
          <view class="card-title">
            <text class="card-name">{{ card.nickname }}</text>
            <text class="card-school">{{ [card.schoolName, card.grade].filter(Boolean).join(' · ') || '同校同学' }}</text>
          </view>
        </view>
        <view v-if="studyLine" class="card-row"><text class="card-label">院系</text><text>{{ studyLine }}</text></view>
        <view v-if="card.skillTags.length" class="card-row">
          <text class="card-label">技能</text>
          <view class="card-tags"><text v-for="tag in card.skillTags" :key="tag" class="card-tag">{{ tag }}</text></view>
        </view>
        <view v-if="card.weeklyHours != null" class="card-row"><text class="card-label">投入</text><text>每周约 {{ card.weeklyHours }} 小时</text></view>
        <view class="card-actions">
          <template v-if="!card.self">
            <button class="ul-secondary" :disabled="busy" @click="toggleBlock">{{ card.blockedByMe ? '取消拉黑' : '拉黑' }}</button>
            <button class="ul-primary" :disabled="busy || card.blockedByMe" @click="openChat">私聊</button>
          </template>
          <button v-else class="ul-secondary" @click="editProfile">编辑我的资料</button>
        </view>
      </view>
      <view v-else class="card-state" role="status">
        <text>{{ failed ? '名片暂时无法加载' : '正在加载名片…' }}</text>
        <button v-if="failed" class="ul-secondary" @click="load">重试</button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import UserAvatar from './UserAvatar.vue'
import { blockUser, unblockUser } from '@/api/chat'
import { fetchUserCard, type UserCard } from '@/api/user'
import { useChatStore } from '@/stores/chat'

const chat = useChatStore()
const card = ref<UserCard | null>(null)
const failed = ref(false)
const busy = ref(false)
const studyLine = computed(() => card.value ? [card.value.college, card.value.academy, card.value.major].filter(Boolean).join(' · ') : '')

async function load() {
  const id = chat.cardUserId
  if (!id) return
  card.value = null
  failed.value = false
  try {
    const result = await fetchUserCard(id)
    if (chat.cardUserId === id) card.value = result
  } catch (error) {
    failed.value = true
    console.error(error)
  }
}

function close() { chat.closeCard() }

function openChat() {
  if (!card.value) return
  const peerId = card.value.userId
  close()
  uni.navigateTo({ url: `/pages/chat/room?peerId=${peerId}` })
}

function editProfile() {
  close()
  uni.navigateTo({ url: '/pages/profile/edit' })
}

function toggleBlock() {
  const current = card.value
  if (!current) return
  if (current.blockedByMe) { void applyBlock(current, false); return }
  uni.showModal({
    title: '拉黑',
    content: `拉黑后你和${current.nickname}都不能再给对方发私聊，可随时在黑名单中取消。`,
    success: result => { if (result.confirm) void applyBlock(current, true) },
  })
}

async function applyBlock(current: UserCard, block: boolean) {
  busy.value = true
  try {
    if (block) await blockUser(current.userId)
    else await unblockUser(current.userId)
    card.value = { ...current, blockedByMe: block }
    uni.showToast({ title: block ? '已拉黑' : '已取消拉黑', icon: 'none' })
  } catch (error) {
    console.error(error)
  } finally {
    busy.value = false
  }
}

watch(() => chat.cardUserId, id => { if (id) void load() }, { immediate: true })
</script>

<style scoped>
.card-mask { position: fixed; inset: 0; z-index: 900; display: flex; align-items: flex-end; justify-content: center; background: rgba(20, 30, 24, .38); }
.card-sheet { width: min(480px, 100%); box-sizing: border-box; padding: 22px 20px calc(22px + env(safe-area-inset-bottom)); border-radius: 22px 22px 0 0; background: var(--ul-surface, #fff); box-shadow: 0 -12px 32px rgba(20, 40, 30, .14); }
.card-body { display: flex; flex-direction: column; gap: 14px; }
.card-head { display: flex; align-items: center; gap: 14px; }
.card-title { display: flex; flex-direction: column; gap: 4px; min-width: 0; }
.card-name { font-size: 20px; font-weight: 750; color: var(--ul-text, #17251e); overflow-wrap: anywhere; }
.card-school { font-size: 13px; color: var(--ul-text-soft, #627168); }
.card-row { display: flex; gap: 12px; align-items: flex-start; font-size: 14px; color: var(--ul-text, #17251e); line-height: 1.6; }
.card-label { flex: none; width: 36px; color: var(--ul-text-soft, #627168); }
.card-tags { display: flex; flex-wrap: wrap; gap: 6px; }
.card-tag { padding: 2px 9px; border-radius: 999px; font-size: 12px; color: var(--ul-primary-strong, #1b624a); background: var(--ul-primary-soft, #dcefe4); }
.card-actions { display: flex; gap: 10px; margin-top: 4px; }
.card-actions button { flex: 1; min-height: 44px; }
.card-state { display: flex; flex-direction: column; align-items: center; gap: 12px; padding: 18px 0; color: var(--ul-text-soft, #627168); }
</style>
