<template>
  <el-container class="layout review-layout">
    <el-aside width="224px" class="aside">
      <div class="brand">
        <span class="brand-mark">U</span>
        <span class="brand-copy">
          <strong>UniLink</strong>
          <small>校园运营工作台</small>
        </span>
      </div>
      <div class="menu-label">校园治理</div>
      <el-menu router :default-active="route.path" class="menu">
        <el-menu-item index="/verifications"><el-icon><Postcard /></el-icon><span>认证审核</span></el-menu-item>
        <el-menu-item index="/alumni"><el-icon><School /></el-icon><span>校友管理</span></el-menu-item>
        <el-menu-item index="/treehole"><el-icon><Moon /></el-icon><span>树洞管理</span></el-menu-item>
        <el-menu-item index="/buddy"><el-icon><Coffee /></el-icon><span>搭子局管理</span></el-menu-item>
        <el-menu-item index="/punctuality"><el-icon><Star /></el-icon><span>靠谱值与赴约记录</span></el-menu-item>
        <el-menu-item index="/chat"><el-icon><ChatDotRound /></el-icon><span>私聊与好友</span></el-menu-item>
        <el-menu-item index="/groups"><el-icon><UserFilled /></el-icon><span>建群管理</span></el-menu-item>
        <el-menu-item index="/workflow"><el-icon><List /></el-icon><span>活动与处理历史</span></el-menu-item>
        <el-menu-item index="/teams"><el-icon><Trophy /></el-icon><span>组队科研管理</span></el-menu-item>
      </el-menu>
      <div v-if="authStore.me" class="aside-status"><span class="status-dot" />{{ authStore.me.schoolName || '校园管理' }}</div>
    </el-aside>
    <el-container>
      <el-header class="header">
        <div class="header-context">
          <span>校园运营</span>
          <strong>{{ pageTitle }}</strong>
        </div>
        <div v-if="authStore.me" class="header-actions">
          <span class="who">
            {{ authStore.me.nickname }}（{{ authStore.me.role === 'admin' ? '管理员' : '普通账号' }}）
          </span>
          <el-button link type="danger" @click="onLogout">退出登录</el-button>
        </div>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import {
  ChatDotRound,
  Coffee,
  List,
  Moon,
  Postcard,
  School,
  Star,
  Trophy,
  UserFilled,
} from '@element-plus/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const pageTitles: Record<string, string> = {
  '/verifications': '认证审核',
  '/alumni': '校友管理',
  '/treehole': '树洞管理',
  '/buddy': '搭子局管理',
  '/punctuality': '靠谱值与赴约记录',
  '/chat': '私聊与好友',
  '/groups': '建群管理',
  '/workflow': '活动与处理历史',
  '/teams': '组队科研管理',
}
const pageTitle = computed(() => pageTitles[route.path] ?? '校园运营')

onMounted(async () => {
  try {
    const me = await authStore.fetchMe()
    if (me.role !== 'admin') {
      authStore.logout()
      await router.push('/login')
    }
  } catch (e) {
    console.error(e)
  }
})

async function onLogout() {
  authStore.logout()
  await router.push('/login')
}
</script>

<style scoped>
.layout {
  height: 100vh;
}

.aside {
  position: relative;
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  background-color: #20312c;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 20px 18px 16px;
  color: #f4f8f6;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  flex-shrink: 0;
  border-radius: 10px;
  color: #20312c;
  background: linear-gradient(145deg, #a8dfc7, #f0c878);
  font-size: 14px;
  font-weight: 800;
}

.brand-copy {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.brand-copy strong {
  font-size: 16px;
  line-height: 1.2;
}

.brand-copy small,
.menu-label {
  color: #91a39b;
  font-size: 10px;
  letter-spacing: 0.08em;
}

.menu-label {
  padding: 8px 22px 4px;
}

.menu {
  flex: 1;
  border-right: none;
}

.aside-status {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 12px 16px 18px;
  padding: 11px 12px;
  border-radius: 10px;
  color: #adbbb5;
  background: rgba(255, 255, 255, 0.05);
  font-size: 11px;
}

.status-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #7fd4b7;
  box-shadow: 0 0 0 4px rgba(127, 212, 183, 0.1);
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: #f4f6f5;
}

.header-context {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.header-context span {
  color: #8a958f;
  font-size: 10px;
  letter-spacing: 0.06em;
}

.header-context strong {
  color: #33433b;
  font-size: 15px;
  font-weight: 650;
}

.header-actions {
  display: flex;
  align-items: center;
}

.who {
  font-size: 14px;
  color: #6e7974;
}

.main {
  background-color: #f4f6f5;
}
</style>

<style src="./admin/refined-admin.css"></style>
