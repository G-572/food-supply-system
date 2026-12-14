<template>
  <el-card v-loading="loading" shadow="never">
    <el-form label-width="90px">
      <el-form-item label="计划日期">
        <el-date-picker
          v-model="form.planDate"
          type="date"
          value-format="YYYY-MM-DD"
          :clearable="false"
        />
      </el-form-item>

      <el-form-item label="备注">
        <el-input
          v-model="form.remark"
          maxlength="255"
          show-word-limit
          placeholder="选填，例如「食堂本周加餐」"
        />
      </el-form-item>

      <el-form-item label="添加商品">
        <el-select
          v-model="pickedId"
          filterable
          clearable
          placeholder="输入商品名称搜索"
          class="product-select"
          @change="addItem"
        >
          <el-option
            v-for="p in products"
            :key="p.id"
            :label="`${p.name}（${p.supplierName}）`"
            :value="p.id"
          />
        </el-select>
      </el-form-item>
    </el-form>

    <el-table :data="items" border>
      <el-table-column prop="productName" label="商品" min-width="150" />
      <el-table-column prop="supplierName" label="供货商" min-width="150" />
      <el-table-column prop="unit" label="单位" width="80" />
      <el-table-column label="单价" width="110" align="right">
        <template #default="{ row }">￥{{ money(row.unitPrice) }}</template>
      </el-table-column>
      <el-table-column label="数量" width="150">
        <template #default="{ row }">
          <el-input-number
            v-model="row.quantity"
            :min="0.01"
            :step="1"
            :precision="2"
            size="small"
          />
        </template>
      </el-table-column>
      <el-table-column label="小计" width="120" align="right">
        <template #default="{ row }">￥{{ money(row.unitPrice * row.quantity) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="80" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="removeItem($index)">移除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="footer">
      <span class="total">合计：<b>￥{{ money(totalAmount) }}</b></span>
      <div>
        <el-button @click="router.back()">返回</el-button>
        <el-button type="primary" :loading="saving" @click="save">
          {{ planId ? '保存修改' : '保存草稿' }}
        </el-button>
      </div>
    </div>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '../api/request'

const route = useRoute()
const router = useRouter()

const planId = route.params.id ? Number(route.params.id) : null

const loading = ref(false)
const saving = ref(false)
const products = ref([])
const items = ref([])
const pickedId = ref(null)

function today() {
  const now = new Date()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day}`
}

const form = reactive({
  planDate: today(),
  remark: ''
})

const totalAmount = computed(() =>
  items.value.reduce((sum, item) => sum + item.unitPrice * item.quantity, 0)
)

function money(value) {
  return Number(value || 0).toFixed(2)
}

async function loadProducts() {
  const data = await request.get('/products', {
    // 停用供货商的商品不再出现在可选项里
    params: { pageNum: 1, pageSize: 100, status: 'ON_SALE', onlyActiveSupplier: true }
  })
  products.value = data.records
}

async function loadDetail() {
  const data = await request.get(`/plans/${planId}`)
  if (data.status !== 'DRAFT') {
    ElMessage.warning('已发送的计划不能再修改')
    router.replace('/plans')
    return
  }

  form.planDate = data.planDate
  form.remark = data.remark || ''
  items.value = (data.items || []).map((item) => ({
    productId: item.productId,
    productName: item.productName,
    supplierName: item.supplierName,
    unit: item.unit,
    unitPrice: Number(item.unitPrice),
    quantity: Number(item.quantity)
  }))
}

function addItem(productId) {
  if (!productId) {
    return
  }
  pickedId.value = null

  if (items.value.some((item) => item.productId === productId)) {
    ElMessage.warning('这个商品已经在明细里了')
    return
  }

  const product = products.value.find((p) => p.id === productId)
  if (!product) {
    return
  }

  items.value.push({
    productId: product.id,
    productName: product.name,
    supplierName: product.supplierName,
    unit: product.unit,
    unitPrice: Number(product.price),
    quantity: 1
  })
}

function removeItem(index) {
  items.value.splice(index, 1)
}

async function save() {
  if (!items.value.length) {
    ElMessage.warning('请至少添加一个商品')
    return
  }

  const payload = {
    planDate: form.planDate,
    remark: form.remark || null,
    items: items.value.map((item) => ({
      productId: item.productId,
      quantity: item.quantity
    }))
  }

  saving.value = true
  try {
    if (planId) {
      await request.put(`/plans/${planId}`, payload)
      ElMessage.success('计划已保存')
    } else {
      await request.post('/plans', payload)
      ElMessage.success('草稿已保存')
    }
    router.replace('/plans')
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  loading.value = true
  try {
    await loadProducts()
    if (planId) {
      await loadDetail()
    }
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.product-select {
  width: 320px;
}

.footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 16px;
}

.total {
  font-size: 14px;
  color: #5c6b7f;
}

.total b {
  font-size: 18px;
  color: #e6a23c;
}
</style>
