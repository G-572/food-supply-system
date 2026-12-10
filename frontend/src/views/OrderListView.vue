<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-select
        v-model="query.status"
        placeholder="全部状态"
        clearable
        class="status-select"
        @change="reload"
      >
        <el-option
          v-for="(label, value) in STATUS_TEXT"
          :key="value"
          :label="label"
          :value="value"
        />
      </el-select>

      <el-input
        v-model="query.planNo"
        placeholder="计划单号"
        clearable
        class="plan-input"
        @keyup.enter="reload"
      />

      <el-button type="primary" plain @click="reload">查询</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="orderNo" :label="orderLabel + '号'" min-width="150" />
      <el-table-column prop="planNo" label="所属计划" min-width="150" />
      <el-table-column prop="supplierName" label="供货商" min-width="140" />
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="tagType(row.status)">{{ STATUS_TEXT[row.status] || row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="金额" width="120" align="right">
        <template #default="{ row }">￥{{ money(row.totalAmount) }}</template>
      </el-table-column>
      <el-table-column label="创建时间" width="160">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="230" align="center">
        <template #default="{ row }">
          <div class="action-row">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button
              v-for="action in availableActions(row)"
              :key="action.key"
              link
              :type="action.type || 'primary'"
              @click="act(row, action.key)"
            >
              {{ action.label }}
            </el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="query.pageNum"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="load"
        @size-change="reload"
      />
    </div>

    <el-drawer v-model="detailVisible" :title="orderLabel + '详情'" size="540px">
      <el-descriptions :column="1" border>
        <el-descriptions-item :label="orderLabel + '号'">{{ detail.orderNo }}</el-descriptions-item>
        <el-descriptions-item label="所属计划">{{ detail.planNo }}</el-descriptions-item>
        <el-descriptions-item label="供货商">{{ detail.supplierName }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="tagType(detail.status)">
            {{ STATUS_TEXT[detail.status] || detail.status }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="金额">￥{{ money(detail.totalAmount) }}</el-descriptions-item>
        <el-descriptions-item label="接单时间">{{ formatTime(detail.confirmedAt) || '—' }}</el-descriptions-item>
        <el-descriptions-item label="送达时间">{{ formatTime(detail.deliveredAt) || '—' }}</el-descriptions-item>
        <el-descriptions-item label="收货时间">{{ formatTime(detail.receivedAt) || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="detail.notDeliveredReason" label="未送达原因">
          {{ detail.notDeliveredReason }}
        </el-descriptions-item>
      </el-descriptions>

      <el-table :data="detail.items || []" border class="detail-table">
        <el-table-column prop="productName" label="商品" min-width="120" />
        <el-table-column prop="unit" label="单位" width="70" />
        <el-table-column label="单价" width="100" align="right">
          <template #default="{ row }">￥{{ money(row.unitPrice) }}</template>
        </el-table-column>
        <el-table-column prop="quantity" label="数量" width="90" align="right" />
        <el-table-column label="小计" width="100" align="right">
          <template #default="{ row }">￥{{ money(row.subtotal) }}</template>
        </el-table-column>
      </el-table>
    </el-drawer>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../api/request'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAuthStore()

// 同一张单，采购方视角叫"子单"，供货商视角叫"订单"
const orderLabel = computed(() => (auth.roles.includes('SUPPLIER') ? '订单' : '子单'))

/**
 * 每个动作能在哪些状态下点、要哪个权限码、哪些角色看不到，都写在这里。
 * 后端还会再校验一次，前端这层只是别让用户点到必然失败的按钮。
 */
const ACTIONS = {
  confirm: {
    label: '接单',
    permission: 'order:confirm',
    statuses: ['PENDING_CONFIRM'],
    hideRoles: ['ADMIN']
  },
  reject: {
    label: '驳回',
    permission: 'order:reject',
    statuses: ['PENDING_CONFIRM'],
    type: 'danger',
    hideRoles: ['ADMIN', 'PURCHASER']
  },
  deliver: {
    label: '送达',
    permission: 'order:deliver',
    statuses: ['CONFIRMED']
  },
  // 被拒收的单由供货商补交，状态回到已送达，采购方才能再收货
  redeliver: {
    label: '补交',
    permission: 'order:deliver',
    statuses: ['NOT_DELIVERED'],
    hideRoles: ['ADMIN', 'PURCHASER'],
    path: 'deliver'
  },
  receive: { label: '收货', permission: 'order:receive', statuses: ['DELIVERED'] },
  notDelivered: { label: '未送达', permission: 'order:not-delivered', statuses: ['DELIVERED'], type: 'danger' },
  // 驳回单由采购方处置：明细放回草稿计划，或者直接作废
  reedit: {
    label: '重新编辑',
    permission: 'order:cancel',
    statuses: ['REJECTED'],
    hideRoles: ['SUPPLIER'],
    path: 'reedit'
  },
  cancel: {
    label: '取消',
    permission: 'order:cancel',
    statuses: ['PENDING_CONFIRM', 'CONFIRMED', 'REJECTED'],
    type: 'danger',
    hideRoles: ['SUPPLIER']
  }
}

const STATUS_TEXT = {
  PENDING_CONFIRM: '待接单',
  CONFIRMED: '已接单',
  DELIVERED: '已送达',
  RECEIVED: '已收货',
  REJECTED: '已驳回',
  NOT_DELIVERED: '未送达',
  CANCELLED: '已取消'
}

const TAG_TYPE = {
  PENDING_CONFIRM: 'warning',
  CONFIRMED: 'primary',
  DELIVERED: 'info',
  RECEIVED: 'success',
  REJECTED: 'danger',
  NOT_DELIVERED: 'danger',
  CANCELLED: 'info'
}

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const detailVisible = ref(false)
const detail = ref({})

const query = reactive({
  pageNum: 1,
  pageSize: 10,
  status: '',
  planNo: ''
})

function tagType(status) {
  return TAG_TYPE[status] || 'info'
}

function money(value) {
  return Number(value || 0).toFixed(2)
}

function formatTime(value) {
  return value ? value.replace('T', ' ').slice(0, 16) : ''
}

async function load() {
  loading.value = true
  try {
    const data = await request.get('/orders', {
      params: {
        pageNum: query.pageNum,
        pageSize: query.pageSize,
        status: query.status || undefined,
        planNo: query.planNo || undefined
      }
    })
    rows.value = data.records
    total.value = data.total
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

function reload() {
  query.pageNum = 1
  load()
}

async function openDetail(row) {
  try {
    detail.value = await request.get(`/orders/${row.id}`)
    detailVisible.value = true
  } catch (e) {
    // 拦截器已提示
  }
}

function availableActions(row) {
  return Object.entries(ACTIONS)
    .filter(([, cfg]) => {
      if (!cfg.statuses.includes(row.status)) {
        return false
      }
      if (!auth.hasPermission(cfg.permission)) {
        return false
      }
      return !(cfg.hideRoles || []).some((role) => auth.roles.includes(role))
    })
    .map(([key, cfg]) => ({ key, ...cfg }))
}

async function act(row, key) {
  const cfg = ACTIONS[key]

  if (key === 'notDelivered') {
    let reason = ''
    try {
      const result = await ElMessageBox.prompt('请填写未送达的原因，之后用来和供货商对账', '标记未送达', {
        confirmButtonText: '提交',
        cancelButtonText: '取消',
        inputPlaceholder: '例如：到货数量不足，缺少 2 箱',
        inputValidator: (value) => (value && value.trim() ? true : '原因不能为空')
      })
      reason = result.value.trim()
    } catch (e) {
      return
    }
    await submitAction(row, 'not-delivered', { reason })
    return
  }

  try {
    await ElMessageBox.confirm(`确定对 ${row.orderNo} 执行「${cfg.label}」？`, '操作确认', {
      type: 'warning',
      confirmButtonText: '确定',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }

  const result = await submitAction(row, cfg.path || key, null)
  if (key === 'reedit' && result) {
    // 明细已经放回草稿，直接带去编辑页继续改
    router.push(`/plans/${result}/edit`)
  }
}

async function submitAction(row, path, body) {
  try {
    const data = await request.post(`/orders/${row.id}/${path}`, body)
    ElMessage.success('操作成功')
    load()
    return data
  } catch (e) {
    // 拦截器已提示
    return null
  }
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  display: flex;
  gap: 12px;
  margin-bottom: 16px;
}

.status-select {
  width: 140px;
}

.plan-input {
  width: 180px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.detail-table {
  margin-top: 16px;
}

.action-row {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 2px 10px;
}

.action-row :deep(.el-button) {
  margin-left: 0;
  padding: 0;
}
</style>
