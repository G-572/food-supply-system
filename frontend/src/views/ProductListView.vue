<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-input
        v-model="query.keyword"
        placeholder="商品名称"
        clearable
        class="keyword"
        @keyup.enter="reload"
      />
      <el-select v-model="query.category" placeholder="全部分类" clearable class="short" @change="reload">
        <el-option v-for="c in categories" :key="c" :label="c" :value="c" />
      </el-select>
      <el-select v-model="query.status" placeholder="全部状态" clearable class="short" @change="reload">
        <el-option label="在售" value="ON_SALE" />
        <el-option label="下架" value="OFF_SALE" />
      </el-select>
      <el-select
        v-if="isAdmin"
        v-model="query.supplierId"
        placeholder="全部供货商"
        clearable
        class="short"
        @change="reload"
      >
        <el-option v-for="s in suppliers" :key="s.id" :label="s.name" :value="s.id" />
      </el-select>
      <el-button type="primary" plain @click="reload">查询</el-button>
      <span class="spacer"></span>
      <el-button v-if="auth.hasPermission('product:create')" type="primary" @click="openCreate">
        新增商品
      </el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="name" label="商品" min-width="150" />
      <el-table-column prop="supplierName" label="供货商" min-width="150" />
      <el-table-column prop="category" label="分类" width="90" />
      <el-table-column prop="unit" label="单位" width="80" align="center" />
      <el-table-column label="单价" width="110" align="right">
        <template #default="{ row }">￥{{ money(row.price) }}</template>
      </el-table-column>
      <el-table-column label="库存" width="110" align="right">
        <template #default="{ row }">{{ row.stockQuantity }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ON_SALE' ? 'success' : 'info'">
            {{ row.status === 'ON_SALE' ? '在售' : '下架' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200" align="center">
        <template #default="{ row }">
          <el-button
            v-if="auth.hasPermission('product:update')"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-if="auth.hasPermission('product:update')"
            link
            type="warning"
            @click="toggleStatus(row)"
          >
            {{ row.status === 'ON_SALE' ? '下架' : '上架' }}
          </el-button>
          <el-button
            v-if="auth.hasPermission('product:delete')"
            link
            type="danger"
            @click="remove(row)"
          >
            删除
          </el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑商品' : '新增商品'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item v-if="isAdmin" label="供货商" prop="supplierId">
          <el-select v-model="form.supplierId" placeholder="选择供货商" class="full">
            <el-option v-for="s in suppliers" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="商品名称" prop="name">
          <el-input v-model="form.name" maxlength="100" />
        </el-form-item>
        <el-form-item label="分类" prop="category">
          <el-input v-model="form.category" maxlength="50" placeholder="如 肉类、蔬菜" />
        </el-form-item>
        <el-form-item label="单位" prop="unit">
          <el-input v-model="form.unit" maxlength="20" placeholder="如 斤、箱、桶" />
        </el-form-item>
        <el-form-item label="单价" prop="price">
          <el-input-number v-model="form.price" :min="0" :precision="2" :step="0.5" class="full" />
        </el-form-item>
        <el-form-item label="库存" prop="stockQuantity">
          <el-input-number v-model="form.stockQuantity" :min="0" :precision="2" class="full" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../api/request'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const isAdmin = computed(() => auth.roles.includes('ADMIN'))

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const formRef = ref()
const suppliers = ref([])
const categories = ['肉类', '禽蛋', '蔬菜', '粮油', '水产', '调料']

const query = reactive({
  pageNum: 1,
  pageSize: 10,
  keyword: '',
  category: '',
  status: '',
  supplierId: null
})

const form = reactive({
  id: null,
  supplierId: null,
  name: '',
  category: '',
  unit: '',
  price: 0,
  stockQuantity: 0,
  remark: ''
})

const rules = {
  supplierId: [{ required: true, message: '请选择供货商', trigger: 'change' }],
  name: [{ required: true, message: '请输入商品名称', trigger: 'blur' }],
  unit: [{ required: true, message: '请输入计量单位', trigger: 'blur' }],
  price: [{ required: true, message: '请输入单价', trigger: 'blur' }]
}

function money(value) {
  return Number(value || 0).toFixed(2)
}

async function load() {
  loading.value = true
  try {
    const data = await request.get('/products', {
      params: {
        pageNum: query.pageNum,
        pageSize: query.pageSize,
        keyword: query.keyword || undefined,
        category: query.category || undefined,
        status: query.status || undefined,
        supplierId: query.supplierId || undefined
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

async function loadSuppliers() {
  if (!isAdmin.value) {
    return
  }
  try {
    const data = await request.get('/suppliers', { params: { pageNum: 1, pageSize: 100 } })
    suppliers.value = data.records
  } catch (e) {
    // 拦截器已提示
  }
}

function resetForm() {
  form.id = null
  form.supplierId = null
  form.name = ''
  form.category = ''
  form.unit = ''
  form.price = 0
  form.stockQuantity = 0
  form.remark = ''
}

function openCreate() {
  resetForm()
  dialogVisible.value = true
}

function openEdit(row) {
  resetForm()
  Object.assign(form, {
    id: row.id,
    supplierId: row.supplierId,
    name: row.name,
    category: row.category,
    unit: row.unit,
    price: Number(row.price),
    stockQuantity: Number(row.stockQuantity),
    remark: row.remark
  })
  dialogVisible.value = true
}

async function save() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  const payload = {
    supplierId: isAdmin.value ? form.supplierId : null,
    name: form.name,
    category: form.category || null,
    unit: form.unit,
    price: form.price,
    stockQuantity: form.stockQuantity,
    remark: form.remark || null
  }

  saving.value = true
  try {
    if (form.id) {
      await request.put(`/products/${form.id}`, payload)
      ElMessage.success('已保存')
    } else {
      await request.post('/products', payload)
      ElMessage.success('已新增')
    }
    dialogVisible.value = false
    load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const target = row.status === 'ON_SALE' ? 'OFF_SALE' : 'ON_SALE'
  const action = target === 'ON_SALE' ? '上架' : '下架'
  try {
    await ElMessageBox.confirm(`确定${action}「${row.name}」？`, '状态变更', { type: 'warning' })
  } catch (e) {
    return
  }

  try {
    await request.patch(`/products/${row.id}/status`, { status: target })
    ElMessage.success(`已${action}`)
    load()
  } catch (e) {
    // 拦截器已提示
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(`确定删除「${row.name}」？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除'
    })
  } catch (e) {
    return
  }

  try {
    await request.delete(`/products/${row.id}`)
    ElMessage.success('已删除')
    load()
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(async () => {
  await loadSuppliers()
  load()
})
</script>

<style scoped>
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}

.keyword {
  width: 180px;
}

.short {
  width: 130px;
}

.spacer {
  flex: 1;
}

.full {
  width: 100%;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
