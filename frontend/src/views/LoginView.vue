<template>
  <div class="login-page">
    <el-card class="login-card" shadow="always">
      <div class="login-title">食品供货订单管理</div>
      <div class="login-subtitle">食堂采购 · 供货协同</div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        @submit.prevent="submit"
      >
        <el-form-item label="账号" prop="username">
          <div class="account-wrap">
            <el-input
              v-model="form.username"
              placeholder="请输入账号"
              autocomplete="username"
              clearable
            >
              <template #suffix>
                <span class="account-arrow" @click.stop="toggleMenu">▾</span>
              </template>
            </el-input>

            <div v-if="menuVisible" class="account-menu">
              <div
                v-for="name in history"
                :key="name"
                class="account-item"
                @click="pickAccount(name)"
              >
                {{ name }}
              </div>
              <div v-if="!history.length" class="account-empty">暂无历史账号</div>
            </div>
          </div>
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            autocomplete="current-password"
            show-password
            @keyup.enter="submit"
          />
        </el-form-item>

        <div class="remember-row">
          <el-checkbox v-model="remember">记住密码</el-checkbox>
        </div>

        <el-button class="login-button" type="primary" :loading="loading" @click="submit">
          登 录
        </el-button>
      </el-form>

      <div class="login-footer">
        没有账号？<router-link to="/register">注册</router-link>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAuthStore()

const HISTORY_KEY = 'login_history'
const SAVED_KEY = 'login_saved'
const MAX_HISTORY = 5

const formRef = ref()
const loading = ref(false)
const remember = ref(false)
const menuVisible = ref(false)
const history = ref([])
// { 账号: 密码 }，只在勾了"记住密码"时写入
const saved = ref({})

const form = reactive({
  username: '',
  password: ''
})

const rules = {
  username: [{ required: true, message: '请输入账号', trigger: ['blur', 'change'] }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

function readJson(key, fallback) {
  try {
    return JSON.parse(localStorage.getItem(key) || JSON.stringify(fallback))
  } catch (e) {
    return fallback
  }
}

function restore() {
  history.value = readJson(HISTORY_KEY, [])
  saved.value = readJson(SAVED_KEY, {})

  const last = history.value[0]
  if (last) {
    form.username = last
    if (saved.value[last]) {
      form.password = saved.value[last]
      remember.value = true
    }
  }
}

// 选到存过密码的账号就把密码填上，没存过则清空，避免张冠李戴
function pickAccount(name) {
  form.username = name
  menuVisible.value = false
  if (saved.value[name]) {
    form.password = saved.value[name]
    remember.value = true
  } else {
    form.password = ''
    remember.value = false
  }
}

function toggleMenu() {
  menuVisible.value = !menuVisible.value
}

function closeOnOutside(event) {
  if (!menuVisible.value) {
    return
  }
  if (!event.target.closest('.account-wrap')) {
    menuVisible.value = false
  }
}

function persist(username) {
  const list = [username, ...history.value.filter((item) => item !== username)]
  history.value = list.slice(0, MAX_HISTORY)
  localStorage.setItem(HISTORY_KEY, JSON.stringify(history.value))

  const next = { ...saved.value }
  if (remember.value) {
    next[username] = form.password
  } else {
    delete next[username]
  }
  saved.value = next
  localStorage.setItem(SAVED_KEY, JSON.stringify(saved.value))
}

async function submit() {
  if (loading.value) {
    return
  }
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  loading.value = true
  try {
    const user = await auth.login({ ...form })
    persist(form.username)
    ElMessage.success(`欢迎，${user.realName}`)
    router.replace('/')
  } catch (e) {
    // 具体原因由请求拦截器统一提示
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  restore()
  document.addEventListener('click', closeOnOutside)
})

onBeforeUnmount(() => {
  document.removeEventListener('click', closeOnOutside)
})
</script>

<style scoped>
.login-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  background: linear-gradient(135deg, #304156 0%, #4a5f7a 100%);
}

.login-card {
  width: 360px;
  padding: 8px 4px 4px;
}

.login-title {
  font-size: 20px;
  font-weight: 600;
  color: #304156;
  text-align: center;
}

.login-subtitle {
  margin: 6px 0 22px;
  font-size: 12px;
  color: #8a99ab;
  text-align: center;
}

.login-button {
  width: 100%;
  margin-top: 4px;
}

.full {
  width: 100%;
}

.account-wrap {
  position: relative;
  width: 100%;
}

.account-arrow {
  padding-left: 4px;
  font-size: 12px;
  line-height: 1;
  color: #c0c4cc;
  cursor: pointer;
  user-select: none;
}

.account-arrow:hover {
  color: #409eff;
}

.account-menu {
  position: absolute;
  top: calc(100% + 4px);
  left: 0;
  right: 0;
  z-index: 2000;
  padding: 4px 0;
  background: #fff;
  border: 1px solid #e4e7ed;
  border-radius: 4px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.12);
}

.account-item {
  padding: 0 12px;
  font-size: 14px;
  line-height: 28px;
  color: #606266;
  cursor: pointer;
}

.account-item:hover {
  background: #ecf5ff;
  color: #409eff;
}

.account-empty {
  padding: 0 12px;
  font-size: 13px;
  line-height: 28px;
  color: #c0c4cc;
}

.remember-row {
  margin: -6px 0 12px;
  line-height: 1;
}

.login-footer {
  margin-top: 18px;
  font-size: 13px;
  color: #8a99ab;
  text-align: center;
}

.login-footer a {
  color: #409eff;
  text-decoration: none;
}
</style>
