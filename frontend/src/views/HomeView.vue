<template>
  <div v-loading="loading" class="home">
    <div class="welcome">
      <div class="hello">{{ greeting }}，{{ auth.user?.realName }}</div>
      <div class="sub">{{ today }} · {{ roleText }}</div>
    </div>

    <div class="stats">
      <div v-for="item in stats" :key="item.key" class="stat">
        <svg class="stat-icon" :class="'icon-' + item.key" viewBox="0 0 24 24">
          <path :d="ICONS[item.key] || ICONS.default" />
        </svg>
        <div class="stat-body">
          <div class="stat-label">{{ item.label }}</div>
          <div class="stat-value">{{ item.value }}</div>
          <div class="stat-hint">{{ item.hint }}</div>
        </div>
      </div>
    </div>

    <el-card shadow="never" class="todo">
      <div class="todo-head">
        <span class="todo-count">共 {{ summary.todoTotal || 0 }} 条</span>
      </div>

      <div class="todo-body">
        <div v-if="summary.todos?.length" class="todo-list">
          <div v-for="todo in summary.todos" :key="todo.no" class="todo-row">
            <span class="todo-no">{{ todo.no }}</span>
            <span class="todo-supplier">{{ todo.supplierName }}</span>
            <span class="todo-meta">{{ todo.title }}</span>
            <span class="todo-time">{{ todo.meta }}</span>
            <el-tag size="small" :type="tagType(todo.status)">{{ todo.statusText }}</el-tag>
            <el-button link type="primary" @click="goTodo(todo)">去处理</el-button>
          </div>
        </div>

        <div v-else class="empty">
          <svg viewBox="0 0 48 48" class="empty-icon">
            <rect x="10" y="12" width="28" height="24" rx="3" />
            <path d="M17 21h14M17 27h9" />
          </svg>
          <div class="empty-title">今天没有待办</div>
          <div class="empty-sub">新任务进来后会出现在这里</div>
        </div>
      </div>
    </el-card>

    <div class="status-line">
      <span class="status-left">
        <i class="dot" :class="healthOk ? 'ok' : 'bad'"></i>
        {{ healthOk ? '服务状态正常' : '服务异常' }}
      </span>
      <span class="status-right">
        <span>后端 {{ health.status || '-' }} · 数据库 {{ health.database || '-' }}</span>
        <span>{{ healthTime }}</span>
        <el-button link type="primary" :loading="checking" @click="check">重新检查</el-button>
      </span>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import request from '../api/request'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAuthStore()

const ICONS = {
  pending: 'M4 6h16M4 12h16M4 18h10',
  draft: 'M6 3h9l4 4v14H6zM15 3v4h4',
  delivered: 'M4 12l5 5L20 6',
  notDelivered: 'M12 4l9 16H3zM12 10v4',
  monthAmount: 'M12 5v14M8 9h8M8 13h8',
  users: 'M9 11a3 3 0 100-6 3 3 0 000 6zM3 20c0-3 2.5-5 6-5s6 2 6 5',
  suppliers: 'M4 9h16v11H4zM4 9l2-5h12l2 5',
  products: 'M4 8h16v12H4zM4 8l8-4 8 4',
  default: 'M4 6h16v12H4z'
}

const ROLE_TEXT = { ADMIN: '管理员', PURCHASER: '采购员', SUPPLIER: '供货商' }

const loading = ref(false)
const checking = ref(false)
const summary = ref({})
const health = ref({})
const healthTime = ref('')

const stats = computed(() => summary.value.stats || [])

const roleText = computed(() =>
  (auth.user?.roles || []).map((r) => ROLE_TEXT[r] || r).join(' / ')
)

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '凌晨好'
  if (hour < 11) return '早上好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

const today = computed(() => {
  const now = new Date()
  const week = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][now.getDay()]
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day} ${week}`
})

const healthOk = computed(() => health.value.status === 'UP' && health.value.database === 'UP')

const TAG_TYPE = {
  PENDING: 'warning',
  PENDING_CONFIRM: 'warning',
  DELIVERED: 'primary',
  CONFIRMED: 'primary',
  NOT_DELIVERED: 'danger',
  REJECTED: 'danger'
}

function tagType(status) {
  return TAG_TYPE[status] || 'info'
}

function goTodo(todo) {
  router.push(todo?.link || summary.value.todoLink || '/orders')
}

async function loadSummary() {
  loading.value = true
  try {
    summary.value = await request.get('/dashboard/summary')
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

async function check() {
  checking.value = true
  try {
    health.value = await request.get('/health')
    healthTime.value = (health.value.timestamp || '').replace('T', ' ').slice(5, 16)
  } catch (e) {
    health.value = {}
    healthTime.value = ''
  } finally {
    checking.value = false
  }
}

onMounted(() => {
  loadSummary()
  check()
})
</script>

<style scoped>
.home {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.welcome {
  padding: 2px 2px 0;
}

.hello {
  font-size: 18px;
  font-weight: 600;
  color: #304156;
}

.sub {
  margin-top: 4px;
  font-size: 12px;
  color: #8a99ab;
}

.stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.stat {
  display: flex;
  gap: 10px;
  padding: 14px;
  background: #f5f7fa;
  border-radius: 8px;
}

.stat-icon {
  width: 26px;
  height: 26px;
  flex: 0 0 auto;
  fill: none;
  stroke-width: 1.6;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.icon-pending,
.icon-draft {
  stroke: #409eff;
}

.icon-delivered {
  stroke: #67c23a;
}

.icon-notDelivered {
  stroke: #f56c6c;
}

.icon-monthAmount {
  stroke: #e6a23c;
}

.icon-users,
.icon-suppliers,
.icon-products {
  stroke: #909399;
}

.stat-label {
  font-size: 12px;
  color: #8a99ab;
}

.stat-value {
  margin-top: 2px;
  font-size: 26px;
  font-weight: 600;
  line-height: 1.2;
  color: #304156;
}

.stat-hint {
  margin-top: 2px;
  font-size: 11px;
  color: #b9c2ce;
}

.todo :deep(.el-card__body) {
  display: flex;
  flex-direction: column;
  height: 300px;
  padding: 16px 20px;
}

.todo-head {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  margin-bottom: 10px;
  flex: 0 0 auto;
}

/* 内容再多也不撑高卡片，超出就在这块里滚 */
.todo-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding-right: 4px;
}

.todo-body::-webkit-scrollbar {
  width: 6px;
}

.todo-body::-webkit-scrollbar-thumb {
  background: #dcdfe6;
  border-radius: 3px;
}

.todo-body::-webkit-scrollbar-thumb:hover {
  background: #c0c4cc;
}

.todo-count {
  font-size: 12px;
  color: #8a99ab;
}

.todo-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 9px 0;
  border-bottom: 1px solid #f0f2f5;
  font-size: 13px;
}

.todo-row:last-child {
  border-bottom: none;
}

.todo-no {
  width: 150px;
  color: #304156;
}

.todo-supplier {
  width: 150px;
  color: #606266;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.todo-meta {
  flex: 1;
  color: #606266;
}

.todo-time {
  width: 90px;
  color: #8a99ab;
  font-size: 12px;
}

.empty {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
}

.empty-icon {
  width: 44px;
  height: 44px;
  fill: none;
  stroke: #dcdfe6;
  stroke-width: 1.5;
  stroke-linecap: round;
}

.empty-title {
  margin-top: 8px;
  font-size: 13px;
  color: #8a99ab;
}

.empty-sub {
  margin-top: 2px;
  font-size: 12px;
  color: #b9c2ce;
}

.status-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 10px;
  border-top: 1px solid #ebeef5;
  font-size: 12px;
  color: #8a99ab;
}

.status-left,
.status-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  display: inline-block;
}

.dot.ok {
  background: #67c23a;
}

.dot.bad {
  background: #f56c6c;
}
</style>
