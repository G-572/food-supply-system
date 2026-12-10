<template>
  <el-container class="layout">
    <el-aside width="200px" class="aside">
      <div class="logo">食品供货</div>
      <el-menu
        :default-active="route.path"
        router
        class="menu"
        background-color="#304156"
        text-color="#c0ccda"
        active-text-color="#ffd04b"
      >
        <el-menu-item v-for="item in visibleMenus" :key="item.path" :index="item.path">
          {{ item.title }}
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <span class="page-title">{{ pageTitle }}</span>
        <span class="spacer"></span>
        <span class="username">{{ auth.user?.realName }}</span>
        <el-tag v-if="roleText" size="small" class="role-tag">{{ roleText }}</el-tag>
        <el-button link class="logout" @click="handleLogout">退出</el-button>
      </el-header>

      <el-main>
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const menus = [
  { path: '/', title: '首页' },
  { path: '/plans', title: '采购计划', permission: 'plan:read' },
  // 同一张单，采购方视角叫"子单"，供货商视角叫"订单"
  { path: '/orders', title: '子单', supplierTitle: '订单', permission: 'order:read' },
  { path: '/settlements', title: '月结', permission: 'settlement:view' },
  { path: '/products', title: '商品', permission: 'product:read' },
  { path: '/suppliers', title: '供货商', permission: 'supplier:read' },
  { path: '/users', title: '用户管理', permission: 'user:list' },
  { path: '/roles', title: '角色管理', permission: 'role:list' }
]

const ROLE_TEXT = {
  ADMIN: '管理员',
  PURCHASER: '采购员',
  SUPPLIER: '供货商'
}

const isSupplier = computed(() => auth.roles.includes('SUPPLIER'))

const roleText = computed(() =>
  (auth.user?.roles || []).map((r) => ROLE_TEXT[r] || r).join(' / ')
)

const visibleMenus = computed(() =>
  menus
    .filter((item) => !item.permission || auth.hasPermission(item.permission))
    .map((item) => ({
      ...item,
      title: isSupplier.value && item.supplierTitle ? item.supplierTitle : item.title
    }))
)

const pageTitle = computed(() => {
  if (isSupplier.value && route.path.startsWith('/orders')) {
    return '订单'
  }
  return route.meta.title || '首页'
})

async function handleLogout() {
  await auth.logout()
  router.replace('/login')
}
</script>

<style scoped>
.layout {
  min-height: 100vh;
}

.aside {
  background: #304156;
}

.logo {
  height: 56px;
  line-height: 56px;
  color: #fff;
  font-size: 16px;
  letter-spacing: 2px;
  text-align: center;
}

.menu {
  border-right: none;
}

.header {
  display: flex;
  align-items: center;
  gap: 12px;
  background: #fff;
  border-bottom: 1px solid #e6e9ef;
}

.page-title {
  font-size: 15px;
  color: #304156;
}

.spacer {
  flex: 1;
}

.username {
  font-size: 17px;
  font-weight: 500;
  color: #304156;
}

.role-tag {
  background: #ecf5ff;
  border-color: #d9ecff;
  color: #409eff;
}

.logout {
  color: #8a99ab;
}
</style>
