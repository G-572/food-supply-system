<template>
  <div v-loading="loading">
    <el-card shadow="never">
      <div class="toolbar">
        <el-radio-group v-model="mode" @change="onModeChange">
          <el-radio-button value="month">按月</el-radio-button>
          <el-radio-button value="day">按日</el-radio-button>
        </el-radio-group>
        <el-date-picker
          v-if="mode === 'month'"
          v-model="month"
          type="month"
          value-format="YYYY-MM"
          :clearable="false"
          @change="load"
        />
        <el-date-picker
          v-else
          v-model="day"
          type="date"
          value-format="YYYY-MM-DD"
          :clearable="false"
          @change="load"
        />
        <el-button type="primary" plain @click="load">查询</el-button>
        <span class="hint">{{ hint }}</span>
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
      <div class="charts" :class="{ single: mode === 'day' }">
        <div v-if="mode === 'month'" class="chart">
          <div class="chart-head">
            <span class="chart-title">每日收货金额</span>
            <span class="chart-hint">{{ data.month }} · 共 {{ data.orderCount || 0 }} 单</span>
          </div>
          <div class="line-wrap" @mousemove="onHover" @mouseleave="hoverIndex = -1">
            <svg class="line-chart" viewBox="0 0 600 140">
              <g v-for="tick in chart.ticks" :key="tick.label + tick.y">
                <line :x1="chart.left" :y1="tick.y" x2="580" :y2="tick.y" class="grid" />
                <text :x="chart.left - 8" :y="tick.y + 4" class="axis-y">{{ tick.label }}</text>
              </g>

              <polyline :points="chart.polyline" class="line-path" />

              <circle
                v-for="point in chart.points"
                :key="point.day"
                :cx="point.x"
                :cy="point.y"
                r="2.5"
                class="line-dot"
              />

              <g v-if="hover">
                <line :x1="hover.x" y1="12" :x2="hover.x" y2="112" class="guide" />
                <circle :cx="hover.x" :cy="hover.y" r="4.5" class="line-dot active" />
              </g>

              <text
                v-for="label in chart.xLabels"
                :key="label.day"
                :x="label.x"
                y="130"
                class="axis-x"
              >{{ label.day }}</text>
            </svg>

            <div
              v-if="hover"
              class="tip"
              :class="{ below: hover.below }"
              :style="{ left: hover.left, top: hover.top }"
            >
              <div class="tip-date">{{ hover.date }}</div>
              <div class="tip-amount">￥{{ money(hover.amount) }}</div>
              <div class="tip-count">{{ hover.count }} 单</div>
            </div>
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
              <path
                v-for="seg in donut.segments"
                :key="seg.category"
                class="donut-seg"
                :d="seg.path"
                :stroke="seg.color"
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
const day = ref(currentDay())
const mode = ref('month')
const data = ref({})
const loading = ref(false)

const hint = computed(() => (mode.value === 'month'
  ? `只统计当月已收货的${orderLabel.value}`
  : `只统计当天已收货的${orderLabel.value}`))

function currentDay() {
  const now = new Date()
  const m = String(now.getMonth() + 1).padStart(2, '0')
  const d = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${m}-${d}`
}

function onModeChange() {
  load()
}

const hoverIndex = ref(-1)

/** 折线：按当月天数铺满，没有收货记录的那天补 0，纵轴按金额 */
const chart = computed(() => {
  const monthStr = data.value.month || currentMonth()
  const [year, mon] = monthStr.split('-').map(Number)
  const days = new Date(year, mon, 0).getDate()
  const filled = new Map((data.value.daily || []).map((d) => [d.day, d]))

  const rows = []
  for (let i = 1; i <= days; i++) {
    const key = `${monthStr}-${String(i).padStart(2, '0')}`
    const hit = filled.get(key)
    rows.push({
      day: i,
      date: key,
      count: hit ? Number(hit.orderCount) : 0,
      amount: hit ? Number(hit.amount) : 0
    })
  }

  const max = Math.max(1, ...rows.map((r) => r.amount))
  const left = 48
  const right = 580
  const top = 12
  const bottom = 112
  const step = days > 1 ? (right - left) / (days - 1) : 0

  const points = rows.map((r, i) => ({
    ...r,
    x: left + i * step,
    y: bottom - (r.amount / max) * (bottom - top)
  }))

  // 纵轴三条参考线：0、一半、最大值
  const ticks = [0, 0.5, 1].map((ratio) => ({
    y: bottom - ratio * (bottom - top),
    label: ratio === 0 ? '0' : shortMoney(max * ratio)
  }))

  // 横轴标签落在真实数据点上，每 5 天一个，首尾必留
  const xLabels = points
    .filter((p) => p.day === 1
      || p.day === days
      || (p.day % 5 === 0 && days - p.day >= 3))
    .map((p) => ({ day: p.day, x: p.x }))

  return {
    points,
    ticks,
    xLabels,
    days,
    left,
    step,
    polyline: points.map((p) => `${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ')
  }
})

/** 鼠标所在的那一天，用于竖线、高亮点和浮层 */
const hover = computed(() => {
  const point = chart.value.points?.[hoverIndex.value]
  if (!point) {
    return null
  }
  // 贴边的那几天，浮层要收一收，否则会被卡片裁掉
  const left = Math.min(Math.max((point.x / 600) * 100, 10), 90)
  return {
    ...point,
    left: `${left}%`,
    top: `${(point.y / 140) * 100}%`,
    below: point.y < 46
  }
})

function onHover(event) {
  const rect = event.currentTarget.getBoundingClientRect()
  if (!rect.width || !chart.value.step) {
    return
  }
  const x = ((event.clientX - rect.left) / rect.width) * 600
  const index = Math.round((x - chart.value.left) / chart.value.step)
  hoverIndex.value = Math.min(Math.max(index, 0), chart.value.points.length - 1)
}

/** 纵轴刻度用的短写法：过万折成"万"，避免标签太长挤掉画布 */
function shortMoney(value) {
  if (value >= 10000) {
    return `${(value / 10000).toFixed(1)}万`
  }
  return String(Math.round(value))
}

/** 环形：按分类金额占比，全部展示，不合并"其他" */
const donut = computed(() => {
  const palette = [
    '#409eff', '#67c23a', '#e6a23c', '#f56c6c',
    '#909399', '#9b59b6', '#1abc9c', '#e67e22', '#34495e'
  ]
  const list = (data.value.byCategory || [])
    .map((item) => ({
      category: item.category || '未分类',
      amount: Number(item.totalAmount || 0)
    }))
    .sort((a, b) => b.amount - a.amount)

  const total = list.reduce((sum, item) => sum + item.amount, 0)
  const r = 30

  let cursor = 0
  const segments = list.map((item, index) => {
    const ratio = total ? item.amount / total : 0
    const startAngle = cursor * 360
    const endAngle = startAngle + ratio * 360
    cursor += ratio
    return {
      category: item.category,
      ratio,
      color: palette[index % palette.length],
      path: arcPath(r, startAngle, endAngle)
    }
  })

  return { segments, r }
})

/** 圆上某点，0 度指向 12 点方向 */
function pointOnCircle(radius, degree) {
  const rad = ((degree - 90) * Math.PI) / 180
  return [50 + radius * Math.cos(rad), 50 + radius * Math.sin(rad)]
}

/**
 * 一段圆弧的路径。用弧线而不是 dasharray 画，
 * 是因为 dash 拼接处会留下台阶状缺口，放大后很明显。
 */
function arcPath(radius, startDegree, endDegree) {
  const sweep = endDegree - startDegree
  if (sweep >= 359.99) {
    // 只有一类时是整圈，单条 A 命令画不出闭合圆，拆成两段
    const [x1, y1] = pointOnCircle(radius, 0)
    const [x2, y2] = pointOnCircle(radius, 180)
    return `M ${x1} ${y1} A ${radius} ${radius} 0 1 1 ${x2} ${y2} `
      + `A ${radius} ${radius} 0 1 1 ${x1} ${y1}`
  }
  const [x1, y1] = pointOnCircle(radius, startDegree)
  const [x2, y2] = pointOnCircle(radius, endDegree)
  const largeArc = sweep > 180 ? 1 : 0
  return `M ${x1} ${y1} A ${radius} ${radius} 0 ${largeArc} 1 ${x2} ${y2}`
}

function money(value) {
  return Number(value || 0).toFixed(2)
}

async function load() {
  loading.value = true
  try {
    const url = mode.value === 'month' ? '/settlements/monthly' : '/settlements/daily'
    const params = mode.value === 'month' ? { month: month.value } : { date: day.value }
    data.value = await request.get(url, { params })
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
  /* 两列等宽、间距跟上面的统计卡一致，折线图的右边界就正好对上"累计金额"卡片的右边 */
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
}

.chart {
  min-width: 0;
}

.charts.single {
  grid-template-columns: minmax(0, 1fr);
}

.charts.single .donut-wrap {
  justify-content: center;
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

.line-wrap {
  position: relative;
}

.line-chart {
  display: block;
  width: 100%;
  height: auto;
}

.grid {
  stroke: #ebeef5;
  stroke-width: 1;
}

.axis-y {
  font-size: 12px;
  fill: #b9c2ce;
  text-anchor: end;
}

.axis-x {
  font-size: 12px;
  fill: #b9c2ce;
  text-anchor: middle;
}

.guide {
  stroke: #dcdfe6;
  stroke-width: 1;
  stroke-dasharray: 3 3;
}

.line-dot.active {
  stroke: #fff;
  stroke-width: 2;
}

.tip {
  position: absolute;
  transform: translate(-50%, -125%);
  padding: 6px 10px;
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
  font-size: 12px;
  line-height: 1.6;
  white-space: nowrap;
  pointer-events: none;
}

.tip.below {
  transform: translate(-50%, 20%);
}

.tip-date {
  color: #8a99ab;
}

.tip-amount {
  color: #304156;
  font-weight: 600;
}

.tip-count {
  color: #8a99ab;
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

.donut-wrap {
  display: flex;
  align-items: center;
  gap: 16px;
  /* 高度对齐左边折线图的画布高度（折线图 viewBox 600x140，按列宽等比缩放） */
  height: 200px;
}

.donut {
  width: 200px;
  height: 200px;
  margin-left: 40px;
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
  display: grid;
  grid-auto-flow: column;
  grid-template-rows: repeat(4, 24px);
  gap: 0 18px;
  font-size: 12px;
  color: #606266;
}

.legend-row {
  display: flex;
  align-items: center;
  gap: 6px;
  height: 24px;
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
