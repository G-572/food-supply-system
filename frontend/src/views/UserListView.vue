<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-input
        v-model="query.keyword"
        placeholder="账号 / 姓名"
        clearable
        class="keyword"
        @keyup.enter="reload"
      />
      <el-select v-model="query.status" placeholder="全部状态" clearable class="status" @change="reload">
        <el-option label="正常" value="ACTIVE" />
        <el-option label="待审核" value="PENDING" />
        <el-option label="已停用" value="DISABLED" />
        <el-option label="已驳回" value="REJECTED" />
      </el-select>
      <el-button type="primary" plain @click="reload">查询</el-button>
      <span class="spacer"></span>
      <el-button v-if="auth.hasPermission('user:create')" type="primary" @click="openCreate">
        新建账号
      </el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="username" label="账号" width="130" />
      <el-table-column prop="realName" label="姓名" width="110" />
      <el-table-column prop="phone" label="手机号" width="130" />
      <el-table-column label="角色" min-width="140">
        <template #default="{ row }">
          <el-tag v-for="r in row.roles" :key="r" class="role-tag" size="small">{{ roleText(r) }}</el-tag>
          <span v-if="!row.roles?.length" class="muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="150">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="250" align="center">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'PENDING' && auth.hasPermission('user:audit')"
            link
            type="success"
            @click="openAudit(row)"
          >
            审核
          </el-button>
          <el-button
            v-if="auth.hasPermission('user:update')"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-if="auth.hasPermission('user:assign-role')"
            link
            type="primary"
            @click="openRoles(row)"
          >
            角色
          </el-button>
          <el-button
            v-if="auth.hasPermission('user:update')"
            link
            type="warning"
            @click="toggleStatus(row)"
          >
            {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
          </el-button>
          <el-button
            v-if="auth.hasPermission('user:delete')"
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

    <el-dialog v-model="createVisible" title="新建账号" width="480px">
      <el-form ref="createRef" :model="createForm" :rules="createRules" label-width="90px">
        <el-form-item label="账号" prop="username">
          <el-input v-model="createForm.username" placeholder="4-20 位，字母数字下划线" />
        </el-form-item>
        <el-form-item label="初始密码" prop="password">
          <el-input v-model="createForm.password" type="password" show-password placeholder="至少 6 位，含字母和数字" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="createForm.realName" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="createForm.phone" maxlength="11" placeholder="选填" />
        </el-form-item>
        <el-form-item label="角色" prop="roleCodes">
          <el-checkbox-group v-model="createForm.roleCodes">
            <el-checkbox value="PURCHASER">采购员</el-checkbox>
            <el-checkbox value="SUPPLIER">供货商</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item v-if="createForm.roleCodes.includes('SUPPLIER')" label="供货商" prop="supplierId">
          <el-select v-model="createForm.supplierId" placeholder="选择供货商" class="full">
            <el-option v-for="s in suppliers" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveCreate">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="editVisible" title="编辑账号" width="460px">
      <el-form ref="editRef" :model="editForm" :rules="editRules" label-width="90px">
        <el-form-item label="账号">
          <el-input :model-value="editForm.username" disabled />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="editForm.realName" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="editForm.phone" maxlength="11" />
        </el-form-item>
        <el-form-item label="绑定供货商">
          <el-select v-model="editForm.supplierId" placeholder="不绑定" clearable class="full">
            <el-option v-for="s in suppliers" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveEdit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="rolesVisible" title="分配角色" width="420px">
      <el-checkbox-group v-model="roleForm.roleCodes">
        <el-checkbox value="PURCHASER">采购员</el-checkbox>
        <el-checkbox value="SUPPLIER">供货商</el-checkbox>
      </el-checkbox-group>
      <div class="dialog-hint">管理员账号不通过这里调整。</div>
      <template #footer>
        <el-button @click="rolesVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveRoles">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="auditVisible" title="审核注册申请" width="460px">
      <el-form label-width="90px">
        <el-form-item label="账号">
          <span>{{ auditRow?.username }}（{{ auditRow?.realName }}）</span>
        </el-form-item>
        <el-form-item label="申请身份">
          <span>{{ roleText(auditRow?.appliedRole) || '—' }}</span>
        </el-form-item>
        <el-form-item label="审核结果">
          <el-radio-group v-model="auditForm.approved">
            <el-radio :value="true">通过</el-radio>
            <el-radio :value="false">驳回</el-radio>
          </el-radio-group>
        </el-form-item>
        <template v-if="auditForm.approved">
          <el-form-item label="角色">
            <el-select v-model="auditForm.roleCode" class="full">
              <el-option label="供货商" value="SUPPLIER" />
              <el-option label="采购员" value="PURCHASER" />
            </el-select>
          </el-form-item>
          <el-form-item v-if="auditForm.roleCode === 'SUPPLIER'" label="绑定供货商">
            <el-select v-model="auditForm.supplierId" placeholder="选择供货商" class="full">
              <el-option v-for="s in suppliers" :key="s.id" :label="s.name" :value="s.id" />
            </el-select>
          </el-form-item>
        </template>
        <el-form-item v-else label="驳回原因">
          <el-input v-model="auditForm.reason" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="auditVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveAudit">提交</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../api/request'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()

const STATUS_TEXT = {
  ACTIVE: '正常',
  PENDING: '待审核',
  DISABLED: '已停用',
  REJECTED: '已驳回'
}

const STATUS_TYPE = {
  ACTIVE: 'success',
  PENDING: 'warning',
  DISABLED: 'info',
  REJECTED: 'danger'
}

const ROLE_TEXT = {
  ADMIN: '管理员',
  PURCHASER: '采购员',
  SUPPLIER: '供货商'
}

const rows = ref([])
const total = ref(0)
const loading = ref(false)
const saving = ref(false)
const suppliers = ref([])

const createVisible = ref(false)
const editVisible = ref(false)
const rolesVisible = ref(false)
const auditVisible = ref(false)
const createRef = ref()
const editRef = ref()

const query = reactive({
  pageNum: 1,
  pageSize: 10,
  keyword: '',
  status: ''
})

const createForm = reactive({
  username: '',
  password: '',
  realName: '',
  phone: '',
  roleCodes: [],
  supplierId: null
})

const editForm = reactive({
  id: null,
  username: '',
  realName: '',
  phone: '',
  supplierId: null
})

const roleForm = reactive({
  id: null,
  roleCodes: []
})

const auditRow = ref(null)
const auditForm = reactive({
  approved: true,
  roleCode: 'SUPPLIER',
  supplierId: null,
  reason: ''
})

const createRules = {
  username: [
    { required: true, message: '请输入账号', trigger: 'blur' },
    { min: 4, max: 20, message: '长度 4-20 位', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]+$/, message: '只能包含字母、数字和下划线', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { pattern: /^(?=.*[A-Za-z])(?=.*\d).{6,}$/, message: '至少 6 位，含字母和数字', trigger: 'blur' }
  ],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  roleCodes: [{ required: true, type: 'array', min: 1, message: '请至少选一个角色', trigger: 'change' }],
  supplierId: [{ required: true, message: '请选择供货商', trigger: 'change' }]
}

const editRules = {
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }]
}

function roleText(code) {
  return ROLE_TEXT[code] || code
}

function statusText(status) {
  return STATUS_TEXT[status] || status
}

function statusType(status) {
  return STATUS_TYPE[status] || 'info'
}

function formatTime(value) {
  return value ? value.replace('T', ' ').slice(0, 16) : ''
}

async function load() {
  loading.value = true
  try {
    const data = await request.get('/users', {
      params: {
        pageNum: query.pageNum,
        pageSize: query.pageSize,
        keyword: query.keyword || undefined,
        status: query.status || undefined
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
  try {
    const data = await request.get('/suppliers', { params: { pageNum: 1, pageSize: 100 } })
    suppliers.value = data.records
  } catch (e) {
    // 拦截器已提示
  }
}

function openCreate() {
  Object.assign(createForm, {
    username: '',
    password: '',
    realName: '',
    phone: '',
    roleCodes: [],
    supplierId: null
  })
  createVisible.value = true
}

async function saveCreate() {
  const valid = await createRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  saving.value = true
  try {
    await request.post('/users', {
      username: createForm.username,
      password: createForm.password,
      realName: createForm.realName,
      phone: createForm.phone || null,
      roleCodes: createForm.roleCodes,
      supplierId: createForm.roleCodes.includes('SUPPLIER') ? createForm.supplierId : null
    })
    ElMessage.success('已创建')
    createVisible.value = false
    load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

function openEdit(row) {
  Object.assign(editForm, {
    id: row.id,
    username: row.username,
    realName: row.realName,
    phone: row.phone,
    supplierId: row.supplierId
  })
  editVisible.value = true
}

async function saveEdit() {
  const valid = await editRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  saving.value = true
  try {
    await request.put(`/users/${editForm.id}`, {
      realName: editForm.realName,
      phone: editForm.phone || null,
      supplierId: editForm.supplierId
    })
    ElMessage.success('已保存')
    editVisible.value = false
    load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

function openRoles(row) {
  roleForm.id = row.id
  roleForm.roleCodes = [...(row.roles || [])].filter((r) => r !== 'ADMIN')
  rolesVisible.value = true
}

async function saveRoles() {
  if (!roleForm.roleCodes.length) {
    ElMessage.warning('请至少选择一个角色')
    return
  }

  saving.value = true
  try {
    await request.put(`/users/${roleForm.id}/roles`, { roleCodes: roleForm.roleCodes })
    ElMessage.success('角色已更新')
    rolesVisible.value = false
    load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

function openAudit(row) {
  auditRow.value = row
  auditForm.approved = true
  auditForm.roleCode = row.appliedRole || 'SUPPLIER'
  auditForm.supplierId = row.supplierId
  auditForm.reason = ''
  auditVisible.value = true
}

async function saveAudit() {
  saving.value = true
  try {
    await request.post(`/users/${auditRow.value.id}/audit`, {
      approved: auditForm.approved,
      roleCode: auditForm.approved ? auditForm.roleCode : null,
      supplierId: auditForm.approved && auditForm.roleCode === 'SUPPLIER' ? auditForm.supplierId : null,
      reason: auditForm.approved ? null : auditForm.reason || null
    })
    ElMessage.success(auditForm.approved ? '已通过' : '已驳回')
    auditVisible.value = false
    load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const target = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const action = target === 'ACTIVE' ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(`确定${action}账号「${row.username}」？`, '状态变更', { type: 'warning' })
  } catch (e) {
    return
  }

  try {
    await request.patch(`/users/${row.id}/status`, { status: target })
    ElMessage.success(`已${action}`)
    load()
  } catch (e) {
    // 拦截器已提示
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(`确定删除账号「${row.username}」？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除'
    })
  } catch (e) {
    return
  }

  try {
    await request.delete(`/users/${row.id}`)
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
  gap: 12px;
  margin-bottom: 16px;
}

.keyword {
  width: 180px;
}

.status {
  width: 130px;
}

.spacer {
  flex: 1;
}

.role-tag {
  margin-right: 4px;
}

.muted {
  color: #b9c2ce;
}

.full {
  width: 100%;
}

.dialog-hint {
  margin-top: 12px;
  font-size: 12px;
  color: #8a99ab;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
