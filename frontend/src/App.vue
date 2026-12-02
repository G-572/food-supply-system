<template>
  <el-container class="layout">
    <el-header v-if="auth.isLoggedIn" class="header">
      <span class="brand">食品供货订单管理</span>
      <span class="hint">前端骨架</span>
      <span class="spacer"></span>
      <span class="username">{{ auth.user?.realName }}</span>
      <el-button link class="logout" @click="handleLogout">退出</el-button>
    </el-header>

    <el-main :class="{ plain: !auth.isLoggedIn }">
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { useAuthStore } from './stores/auth'

const router = useRouter()
const auth = useAuthStore()

async function handleLogout() {
  await auth.logout()
  router.replace('/login')
}
</script>

<style>
body {
  margin: 0;
  background: #f5f7fa;
  font-family: "Microsoft YaHei", system-ui, -apple-system, sans-serif;
}

.layout {
  min-height: 100vh;
}

.header {
  display: flex;
  align-items: center;
  gap: 12px;
  background: #304156;
  color: #fff;
}

.brand {
  font-size: 17px;
  letter-spacing: 1px;
}

.hint {
  font-size: 12px;
  color: #9fb0c4;
}

.spacer {
  flex: 1;
}

.username {
  font-size: 13px;
  color: #dbe4ef;
}

.logout {
  color: #9fb0c4;
}

.plain {
  padding: 0;
}
</style>
