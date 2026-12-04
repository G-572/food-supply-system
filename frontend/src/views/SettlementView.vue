<template>
  <div v-loading="loading">
    <el-card shadow="never">
      <div class="toolbar">
        <el-date-picker
          v-model="month"
          type="month"
          value-format="YYYY-MM"
          :clearable="false"
          @change="load"
        />
        <el-button type="primary" plain @click="load">查询</el-button>
        <span class="hint">只统计当月已收货的子单</span>
      </div>

      <div class="stats">
        <el-card shadow="never" class="stat">
          <div class="stat-label">累计金额</div>
          <div class="stat-value amount">￥{{ money(data.totalAmount) }}</div>
        </el-card>
        <el-card shadow="never" class="stat">
          <div class="stat-label">收货单数</div>
          <div class="stat-value">{{ data.orderCount || 0 }}</div>
        </el-card>
      </div>
    </el-card>

    <el-card shadow="never" class="block">
      <template #header>按供货商</template>
      <el-table :data="data.bySupplier || []" border>
        <el-table-column prop="supplierName" label="供货商" min-width="180" />
        <el-table-column prop="orderCount" label="单数" width="100" align="center" />
        <el-table-column label="金额" width="150" align="right">
          <template #default="{ row }">￥{{ money(row.totalAmount) }}</template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card shadow="never" class="block">
      <template #header>按商品</template>
      <el-table :data="data.byProduct || []" border>
        <el-table-column prop="productName" label="商品" min-width="160" />
        <el-table-column prop="unit" label="单位" width="80" align="center" />
        <el-table-column prop="totalQuantity" label="数量" width="110" align="right" />
        <el-table-column prop="orderCount" label="单数" width="90" align="center" />
        <el-table-column label="金额" width="140" align="right">
          <template #default="{ row }">￥{{ money(row.totalAmount) }}</template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import request from '../api/request'

function currentMonth() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

const month = ref(currentMonth())
const data = ref({})
const loading = ref(false)

function money(value) {
  return Number(value || 0).toFixed(2)
}

async function load() {
  loading.value = true
  try {
    data.value = await request.get('/settlements/monthly', {
      params: { month: month.value }
    })
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
}

.hint {
  font-size: 12px;
  color: #8a99ab;
}

.stats {
  display: flex;
  gap: 16px;
  margin-top: 18px;
}

.stat {
  flex: 1;
  background: #fafbfc;
}

.stat-label {
  font-size: 13px;
  color: #8a99ab;
}

.stat-value {
  margin-top: 8px;
  font-size: 26px;
  font-weight: 500;
  color: #304156;
}

.stat-value.amount {
  color: #d85a30;
}

.block {
  margin-top: 16px;
}
</style>
