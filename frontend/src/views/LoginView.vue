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
          <el-input
            v-model="form.username"
            placeholder="请输入账号"
            autocomplete="username"
            clearable
          />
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

        <el-button class="login-button" type="primary" :loading="loading" @click="submit">
          登 录
        </el-button>
      </el-form>

      <div class="login-footer">
        没有账号？<router-link to="/register">供货商注册</router-link>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAuthStore()

const formRef = ref()
const loading = ref(false)
const form = reactive({
  username: '',
  password: ''
})

const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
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
    ElMessage.success(`欢迎，${user.realName}`)
    router.replace('/')
  } catch (e) {
    // 具体原因由请求拦截器统一提示
  } finally {
    loading.value = false
  }
}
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
