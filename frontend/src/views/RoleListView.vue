<template>
  <el-card shadow="never">
    <div class="toolbar">
      <span class="hint">角色决定权限码，权限码决定接口和菜单能不能访问</span>
      <span class="spacer"></span>
      <el-button v-if="auth.hasPermission('role:create')" type="primary" @click="openCreate">
        新增角色
      </el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="roleCode" label="编码" width="140" />
      <el-table-column prop="roleName" label="名称" width="140" />
      <el-table-column prop="description" label="描述" min-width="200" show-overflow-tooltip />
      <el-table-column prop="userCount" label="用户数" width="90" align="center" />
      <el-table-column label="权限数" width="90" align="center">
        <template #default="{ row }">{{ row.permissionCodes?.length || 0 }}</template>
      </el-table-column>
      <el-table-column label="操作" width="230" align="center">
        <template #default="{ row }">
          <el-button
            v-if="auth.hasPermission('role:assign-permission')"
            link
            type="primary"
            @click="openPermissions(row)"
          >
            权限
          </el-button>
          <el-button
            v-if="auth.hasPermission('role:update')"
            link
            type="primary"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-if="auth.hasPermission('role:delete')"
            link
            type="danger"
            @click="remove(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="formVisible" :title="form.id ? '编辑角色' : '新增角色'" width="460px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="编码" prop="roleCode">
          <el-input v-model="form.roleCode" :disabled="!!form.id" placeholder="大写字母，如 WAREHOUSE" />
        </el-form-item>
        <el-form-item label="名称" prop="roleName">
          <el-input v-model="form.roleName" maxlength="50" />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="permVisible" :title="`分配权限 · ${permRole?.roleName || ''}`" width="620px">
      <div v-loading="permLoading" class="perm-box">
        <div v-for="group in groupedPermissions" :key="group.module" class="perm-group">
          <div class="perm-module">
            <el-checkbox
              :model-value="isModuleChecked(group)"
              :indeterminate="isModuleIndeterminate(group)"
              @change="(checked) => toggleModule(group, checked)"
            >
              {{ moduleText(group.module) }}
            </el-checkbox>
          </div>
          <el-checkbox-group v-model="checkedCodes">
            <el-checkbox v-for="p in group.items" :key="p.permCode" :value="p.permCode">
              {{ p.permName }}
            </el-checkbox>
          </el-checkbox-group>
        </div>
      </div>
      <template #footer>
        <el-button @click="permVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="savePermissions">保存</el-button>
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

const MODULE_TEXT = {
  user: '用户管理',
  role: '角色管理',
  permission: '权限查看',
  supplier: '供货商',
  product: '商品',
  plan: '采购计划',
  order: '子单',
  settlement: '月结'
}

const rows = ref([])
const loading = ref(false)
const saving = ref(false)
const formVisible = ref(false)
const permVisible = ref(false)
const permLoading = ref(false)
const formRef = ref()

const permissions = ref([])
const checkedCodes = ref([])
const permRole = ref(null)

const form = reactive({
  id: null,
  roleCode: '',
  roleName: '',
  description: ''
})

const rules = {
  roleCode: [
    { required: true, message: '请输入角色编码', trigger: 'blur' },
    { pattern: /^[A-Z][A-Z0-9_]*$/, message: '只能是大写字母、数字和下划线', trigger: 'blur' }
  ],
  roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }]
}

const groupedPermissions = computed(() => {
  const map = new Map()
  permissions.value.forEach((p) => {
    if (!map.has(p.module)) {
      map.set(p.module, [])
    }
    map.get(p.module).push(p)
  })
  return [...map.entries()].map(([module, items]) => ({ module, items }))
})

function moduleText(module) {
  return MODULE_TEXT[module] || module
}

async function load() {
  loading.value = true
  try {
    rows.value = await request.get('/roles')
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

async function loadPermissions() {
  if (permissions.value.length) {
    return
  }
  permissions.value = await request.get('/permissions')
}

function openCreate() {
  Object.assign(form, { id: null, roleCode: '', roleName: '', description: '' })
  formVisible.value = true
}

function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    roleCode: row.roleCode,
    roleName: row.roleName,
    description: row.description
  })
  formVisible.value = true
}

async function save() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  const payload = {
    roleCode: form.roleCode,
    roleName: form.roleName,
    description: form.description || null
  }

  saving.value = true
  try {
    if (form.id) {
      await request.put(`/roles/${form.id}`, payload)
      ElMessage.success('已保存')
    } else {
      await request.post('/roles', payload)
      ElMessage.success('已新增')
    }
    formVisible.value = false
    load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function openPermissions(row) {
  permRole.value = row
  permVisible.value = true
  permLoading.value = true
  try {
    await loadPermissions()
    checkedCodes.value = [...(row.permissionCodes || [])]
  } catch (e) {
    // 拦截器已提示
  } finally {
    permLoading.value = false
  }
}

function isModuleChecked(group) {
  return group.items.every((p) => checkedCodes.value.includes(p.permCode))
}

function isModuleIndeterminate(group) {
  const count = group.items.filter((p) => checkedCodes.value.includes(p.permCode)).length
  return count > 0 && count < group.items.length
}

function toggleModule(group, checked) {
  const codes = group.items.map((p) => p.permCode)
  if (checked) {
    checkedCodes.value = [...new Set([...checkedCodes.value, ...codes])]
  } else {
    checkedCodes.value = checkedCodes.value.filter((code) => !codes.includes(code))
  }
}

async function savePermissions() {
  // 后端按 id 收，界面上按权限码勾选，提交前转一次
  const permissionIds = permissions.value
    .filter((p) => checkedCodes.value.includes(p.permCode))
    .map((p) => p.id)

  saving.value = true
  try {
    await request.put(`/roles/${permRole.value.id}/permissions`, { permissionIds })
    ElMessage.success('权限已更新')
    permVisible.value = false
    load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(`确定删除角色「${row.roleName}」？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除'
    })
  } catch (e) {
    return
  }

  try {
    await request.delete(`/roles/${row.id}`)
    ElMessage.success('已删除')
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
  align-items: center;
  margin-bottom: 16px;
}

.hint {
  font-size: 12px;
  color: #8a99ab;
}

.spacer {
  flex: 1;
}

.perm-box {
  max-height: 460px;
  overflow-y: auto;
}

.perm-group {
  padding: 10px 0;
  border-bottom: 1px solid #eef1f5;
}

.perm-group:last-child {
  border-bottom: none;
}

.perm-module {
  margin-bottom: 6px;
}
</style>
