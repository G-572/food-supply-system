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
        <span class="hint">只统计当月已收货的{{ orderLabel }}</span>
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
      <div class="charts">
        <div class="chart">
          <div class="chart-head">
            <span class="chart-title">每日收货量</span>
            <span class="chart-hint">{{ data.month }} · 共 {{ data.orderCount || 0 }} 单</span>
          </div>
          <svg class="line-chart" viewBox="0 0 600 150">
            <line x1="28" y1="118" x2="572" y2="118" class="grid" />
            <line x1="28" y1="72" x2="572" y2="72" class="grid" />
            <line x1="28" y1="26" x2="572" y2="26" class="grid" />
            <polyline :points="chart.polyline" class="line-path" />
            <circle
              v-for="point in chart.points"
              :key="point.day"
              :cx="point.x"
              :cy="point.y"
              r="2.5"
              class="line-dot"
            />
          </svg>
          <div class="axis">
            <span>01 日</span>
            <span>月中</span>
            <span>{{ chart.days }} 日</span>
          </div>
        </div>

        <div class="chart">
          <div class="chart-head">
            <span class="chart-title">金额构成</span>
            <span class="chart-hint">按商品分类</span>
          </div>
          <div v-if="donut.segments.length" class="donut-wrap">
            <svg viewBox="0 0 100 100" class="donut">
              <circle cx="50" cy="50" :r="donut.r" class="donut-track" />
              <circle
                v-for="seg in donut.segments"
                :key="seg.category"
                cx="50"
                cy="50"
                :r="donut.r"
                class="donut-seg"
                :stroke="seg.color"
                :stroke-dasharray="`${seg.dash} ${donut.circumference - seg.dash}`"
                :stroke-dashoffset="-seg.offset"
                transform="rotate(-90 50 50)"
              />
            </svg>
            <div class="legend">
              <div v-for="seg in donut.segments" :key="seg.category" class="legend-row">
                <i class="legend-dot" :style="{ background: seg.color }"></i>
                <span class="legend-name">{{ seg.category }}</span>
                <span class="legend-pct">{{ Math.round(seg.ratio * 100) }}%</span>
              </div>
            </div>
          </div>
          <div v-else class="chart-empty">本月还没有收货记录</div>
        </div>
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
import { computed, onMounted, ref } from 'vue'
import request from '../api/request'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()

// 同一张单，采购方视角叫"子单"，供货商视角叫"订单"
const orderLabel = computed(() => (auth.roles.includes('SUPPLIER') ? '订单' : '子单'))

function currentMonth() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

const month = ref(currentMonth())
const data = ref({})
const loading = ref(false)

/** 折线：按当月天数铺满，没有收货记录的那天补 0 */
const chart = computed(() => {
  const monthStr = data.value.month || currentMonth()
  const [year, mon] = monthStr.split('-').map(Number)
  const days = new Date(year, mon, 0).getDate()
  const filled = new Map((data.value.daily || []).map((d) => [d.day, d]))

  const counts = []
  for (let i = 1; i <= days; i++) {
    const key = `${monthStr}-${String(i).padStart(2, '0')}`
    const hit = filled.get(key)
    counts.push({ day: i, count: hit ? Number(hit.orderCount) : 0 })
  }

  const max = Math.max(1, ...counts.map((c) => c.count))
  const left = 28
  const right = 572
  const top = 26
  const bottom = 118
  const step = days > 1 ? (right - left) / (days - 1) : 0

  const points = counts.map((c, i) => ({
    day: c.day,
    count: c.count,
    x: left + i * step,
    y: bottom - (c.count / max) * (bottom - top)
  }))

  return {
    days,
    points,
    polyline: points.map((p) => `${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ')
  }
})

/** 环形：按分类金额占比，超过 4 类的并到"其他" */
const donut = computed(() => {
  const palette = ['#409eff', '#67c23a', '#e6a23c', '#f56c6c', '#909399']
  const list = (data.value.byCategory || []).map((item) => ({
    category: item.category || '未分类',
    amount: Number(item.totalAmount || 0)
  }))
  const total = list.reduce((sum, item) => sum + item.amount, 0)
  const r = 30
  const circumference = 2 * Math.PI * r

  const head = list.slice(0, 4)
  const rest = list.slice(4)
  const merged = rest.length
    ? [...head, { category: '其他', amount: rest.reduce((s, i) => s + i.amount, 0) }]
    : head

  let cursor = 0
  const segments = merged.map((item, index) => {
    const ratio = total ? item.amount / total : 0
    const seg = {
      category: item.category,
      ratio,
      color: palette[index % palette.length],
      dash: ratio * circumference,
      offset: cursor * circumference
    }
    cursor += ratio
    return seg
  })

  return { segments, r, circumference }
})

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

.charts {
  display: grid;
  grid-template-columns: 1.5fr 1fr;
  gap: 20px;
}

.chart-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 6px;
}

.chart-title {
  font-size: 13px;
  font-weight: 600;
  color: #304156;
}

.chart-hint {
  font-size: 12px;
  color: #8a99ab;
}

.line-chart {
  width: 100%;
  height: 150px;
}

.grid {
  stroke: #ebeef5;
  stroke-width: 1;
}

.line-path {
  fill: none;
  stroke: #409eff;
  stroke-width: 2;
  stroke-linejoin: round;
}

.line-dot {
  fill: #409eff;
}

.axis {
  display: flex;
  justify-content: space-between;
  padding: 0 24px;
  font-size: 11px;
  color: #b9c2ce;
}

.donut-wrap {
  display: flex;
  align-items: center;
  gap: 14px;
  padding-top: 4px;
}

.donut {
  width: 108px;
  height: 108px;
  flex: 0 0 auto;
}

.donut-track {
  fill: none;
  stroke: #f0f2f5;
  stroke-width: 13;
}

.donut-seg {
  fill: none;
  stroke-width: 13;
}

.legend {
  font-size: 12px;
  color: #606266;
  line-height: 1.9;
}

.legend-row {
  display: flex;
  align-items: center;
  gap: 6px;
}

.legend-dot {
  width: 8px;
  height: 8px;
  border-radius: 2px;
  flex: 0 0 auto;
}

.legend-name {
  min-width: 44px;
}

.legend-pct {
  color: #8a99ab;
}

.chart-empty {
  padding: 42px 0;
  text-align: center;
  font-size: 12px;
  color: #b9c2ce;
}
</style>
