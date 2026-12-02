<template>
  <view class="novo-shell">
    <view class="novo-header">
      <view class="novo-wordmark">
        <text class="novo-wordmark-serif">Uni</text>
        <text class="novo-wordmark-sans">Link</text>
      </view>
      <view class="novo-header-action" @click="onLogout">
        <text>退出账号</text>
      </view>
    </view>

    <view class="novo-main">
      <view class="novo-container">
        <view class="novo-badge">
          {{
            authStatus === 'pending'
              ? '步骤 2/3 · 审核处理中'
              : authStatus === 'rejected'
                ? '步骤 2/3 · 请重新提交'
                : '步骤 2/3 · 校园身份认证'
          }}
        </view>
        <text class="novo-title novo-title--tight">验证高校身份</text>

        <text v-if="authStatus === 'pending'" class="novo-subtitle">
          你的证件材料已提交至管理后台，审核通过后点击下方「刷新审核状态」即可设置头像与昵称进入本校社区。
        </text>
        <text v-else-if="authStatus === 'rejected'" class="novo-subtitle">
          上次提交的证件未通过核验，请重新选择校园邮箱即时认证或上传清晰的学生证照片。
        </text>
        <text v-else class="novo-subtitle">
          为保障纯粹真实的同校交流环境，请选择以下任一方式绑定所属高校；认证完成后即可设置头像与昵称。
        </text>

        <view class="method-stack">
          <view
            v-if="!demoMode"
            :class="['method-item', { 'is-disabled': authStatus === 'pending' }]"
            @click="goEmailVerify"
          >
            <view class="method-body">
              <view class="method-top">
                <text class="method-name">校园教育邮箱认证</text>
                <text class="method-tag">秒级自动通过</text>
              </view>
              <text class="method-desc">使用 `.edu.cn` 高校邮箱接收验证码，核验后立即绑定本校</text>
            </view>
            <view class="method-chevron"><RecruitmentIcon name="next" /></view>
          </view>

          <view
            :class="['method-item', { 'is-disabled': authStatus === 'pending' }]"
            @click="goManualVerify"
          >
            <view class="method-body">
              <view class="method-top">
                <text class="method-name">学生证 / 毕业证人工核验</text>
                <text class="method-tag method-tag--muted">在校生</text>
              </view>
              <text class="method-desc">上传证件内页照片并填写证件姓名，由后台管理员核验放行</text>
            </view>
            <view class="method-chevron"><RecruitmentIcon name="next" /></view>
          </view>
        </view>

        <button
          type="button"
          class="novo-btn-primary"
          style="margin-top: 20px"
          :disabled="checking"
          @click="checkStatus(true)"
        >
          {{ checking ? '正在检查状态…' : '刷新审核状态' }}
        </button>
      </view>
    </view>

    <view class="novo-footer">
      <text>{{ user?.email || 'UniLink Campus Verification' }}</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { computed, ref } from 'vue'
import { routeAfterAuth, type AuthUser } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { getToken } from '@/utils/request'

const store = useUserStore()
const demoMode = import.meta.env.VITE_DEMO_MAILPIT === 'true'
const user = ref<AuthUser | null>(null)
const checking = ref(false)

const authStatus = computed(() => user.value?.authStatus ?? 'none')

async function checkStatus(manual = false) {
  if (!getToken()) {
    uni.reLaunch({ url: '/pages/auth/login' })
    return
  }
  checking.value = true
  try {
    const me = await store.fetchMe()
    if (me.authStatus === 'approved' && me.schoolId !== null) {
      routeAfterAuth(me)
      return
    }
    user.value = me
    if (manual) {
      uni.showToast({
        title: me.authStatus === 'pending' ? '仍在审核中，请稍候' : '请先完成任一认证方式',
        icon: 'none',
      })
    }
  } finally {
    checking.value = false
  }
}

function goEmailVerify() {
  if (authStatus.value === 'pending') return
  uni.navigateTo({ url: '/pages/auth/email-verify' })
}

function goManualVerify() {
  if (authStatus.value === 'pending') return
  uni.navigateTo({ url: '/pages/auth/manual-verify' })
}

function onLogout() {
  store.logout()
  uni.reLaunch({ url: '/pages/auth/login' })
}

checkStatus().catch((err) => console.error(err))
</script>

<style scoped>
@import './novo-auth.css';

.method-stack {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.method-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 16px;
  border-radius: 12px;
  border: 1px solid #d1d1cf;
  background: rgba(248, 248, 246, 0.9);
  cursor: pointer;
  transition: border-color 0.16s ease, background-color 0.16s ease;
}

.method-item:active {
  border-color: #1a1a18;
  background: #fff;
}

.method-item.is-disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.method-body {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.method-top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.method-name {
  font-size: 14.5px;
  font-weight: 600;
  color: #1a1a18;
}

.method-tag {
  padding: 2px 7px;
  border-radius: 6px;
  background: #1a1a18;
  color: #f0f0ee;
  font-size: 10.5px;
  font-weight: 500;
}

.method-tag--muted {
  background: #e2e2df;
  color: #4a4a47;
}

.method-desc {
  font-size: 12px;
  line-height: 1.5;
  color: #6b6b68;
}

.method-chevron {
  flex-shrink: 0;
  font-size: 16px;
  color: #6b6b68;
}
</style>
