<template>
  <el-container class="layout">
    <el-aside width="220px" class="aside">
      <div class="brand">UniLink 管理后台</div>
      <el-menu router :default-active="route.path" class="menu">
        <el-menu-item index="/verifications">认证审核</el-menu-item>
        <el-menu-item index="/alumni">校友管理</el-menu-item>
        <el-menu-item index="/treehole">树洞管理</el-menu-item>
        <el-menu-item index="/buddy">搭子局管理</el-menu-item>
        <el-menu-item index="/punctuality">靠谱值与赴约记录</el-menu-item>
        <el-menu-item index="/chat">私聊与好友</el-menu-item>
        <el-menu-item index="/groups">建群管理</el-menu-item>
        <el-menu-item index="/workflow">活动与处理历史</el-menu-item>
        <el-menu-item index="/teams">组队科研管理</el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="header">
        <span v-if="authStore.me" class="who">
          {{ authStore.me.nickname }}（{{ authStore.me.role === 'admin' ? '管理员' : '普通账号' }}）
        </span>
        <el-button v-if="authStore.me" link type="danger" @click="onLogout">退出登录</el-button>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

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
  background-color: #ffffff;
}

.brand {
  padding: 20px 16px;
  font-size: 18px;
  font-weight: bold;
  color: #409eff;
}

.menu {
  border-right: none;
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: #ffffff;
}

.who {
  font-size: 14px;
  color: #606266;
}

.main {
  background-color: #f5f7fa;
}
</style>
