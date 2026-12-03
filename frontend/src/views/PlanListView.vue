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
        <el-option label="草稿" value="DRAFT" />
        <el-option label="已发送" value="SENT" />
      </el-select>

      <el-date-picker
        v-model="query.planDate"
        type="date"
        value-format="YYYY-MM-DD"
        placeholder="计划日期"
        clearable
        @change="reload"
      />

      <el-button type="primary" plain @click="reload">查询</el-button>
      <span class="spacer"></span>
      <el-button
        v-if="auth.hasPermission('plan:create')"
        type="primary"
        @click="router.push('/plans/new')"
      >
        新建计划
      </el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="planNo" label="计划单号" min-width="150" />
      <el-table-column prop="planDate" label="计划日期" width="120" />
      <el-table-column prop="purchaserName" label="采购员" width="110" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 'DRAFT' ? 'info' : 'success'">
            {{ statusText(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="金额" width="120" align="right">
        <template #default="{ row }">￥{{ Number(row.totalAmount).toFixed(2) }}</template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
      <el-table-column label="创建时间" width="160">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="200" align="center">
        <template #default="{ row }">
          <template v-if="row.status === 'DRAFT'">
            <el-button
              v-if="auth.hasPermission('plan:update')"
              link
              type="primary"
              @click="router.push(`/plans/${row.id}/edit`)"
            >
              编辑
            </el-button>
            <el-button
              v-if="auth.hasPermission('plan:send')"
              link
              type="success"
              @click="send(row)"
            >
              发送
            </el-button>
            <el-button
              v-if="auth.hasPermission('plan:delete')"
              link
              type="danger"
              @click="remove(row)"
            >
              删除
            </el-button>
          </template>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="sendVisible" title="已拆成子单" width="580px">
      <el-alert
        :title="`计划 ${sendResult?.planNo} 共拆出 ${sendResult?.orderCount} 张子单，合计 ￥${money(sendResult?.totalAmount)}`"
        type="success"
        :closable="false"
        show-icon
      />
      <el-table :data="sendResult?.orders || []" border class="send-table">
        <el-table-column prop="orderNo" label="子单号" min-width="150" />
        <el-table-column prop="supplierName" label="供货商" min-width="140" />
        <el-table-column prop="itemCount" label="明细行" width="90" align="center" />
        <el-table-column label="金额" width="110" align="right">
          <template #default="{ row }">￥{{ money(row.totalAmount) }}</template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button type="primary" @click="sendVisible = false">知道了</el-button>
      </template>
    </el-dialog>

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
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../api/request'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAuthStore()

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const sendVisible = ref(false)
const sendResult = ref(null)

const query = reactive({
  pageNum: 1,
  pageSize: 10,
  status: '',
  planDate: ''
})

const STATUS_TEXT = {
  DRAFT: '草稿',
  SENT: '已发送'
}

function statusText(status) {
  return STATUS_TEXT[status] || status
}

function formatTime(value) {
  return value ? value.replace('T', ' ').slice(0, 16) : ''
}

function money(value) {
  return Number(value || 0).toFixed(2)
}

async function load() {
  loading.value = true
  try {
    const data = await request.get('/plans', {
      params: {
        pageNum: query.pageNum,
        pageSize: query.pageSize,
        status: query.status || undefined,
        planDate: query.planDate || undefined
      }
    })
    rows.value = data.records
    total.value = data.total
  } catch (e) {
    // 失败原因由请求拦截器统一提示
  } finally {
    loading.value = false
  }
}

function reload() {
  query.pageNum = 1
  load()
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(`确定删除计划 ${row.planNo}？删除后不可恢复。`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }

  try {
    await request.delete(`/plans/${row.id}`)
    ElMessage.success('已删除')
    load()
  } catch (e) {
    // 拦截器已提示
  }
}

async function send(row) {
  try {
    await ElMessageBox.confirm(
      `发送后计划会按供货商拆成子单，且不能再修改。确定发送 ${row.planNo}？`,
      '发送确认',
      { type: 'warning', confirmButtonText: '发送', cancelButtonText: '取消' }
    )
  } catch (e) {
    return
  }

  try {
    sendResult.value = await request.post(`/plans/${row.id}/send`)
    sendVisible.value = true
    load()
  } catch (e) {
    // 拦截器已提示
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

.spacer {
  flex: 1;
}

.muted {
  color: #b9c2ce;
}

.send-table {
  margin-top: 14px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
