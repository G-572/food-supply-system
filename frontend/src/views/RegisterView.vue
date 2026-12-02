<template>
  <div class="register-page">
    <el-card class="register-card" shadow="always">
      <div class="register-title">注册账号</div>
      <div class="register-subtitle">提交后由管理员审核，审核通过才能登录</div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        @submit.prevent="submit"
      >
        <el-form-item label="账号" prop="username">
          <el-input v-model="form.username" placeholder="4-20 位，字母数字下划线" clearable />
        </el-form-item>

        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="至少 6 位，含字母和数字"
            show-password
          />
        </el-form-item>

        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            placeholder="再输入一次密码"
            show-password
          />
        </el-form-item>

        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" placeholder="请输入真实姓名" />
        </el-form-item>

        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" placeholder="选填" maxlength="11" />
        </el-form-item>

        <el-form-item label="注册身份" prop="appliedRole">
          <el-radio-group v-model="form.appliedRole">
            <el-radio value="SUPPLIER">供货商</el-radio>
            <el-radio value="PURCHASER">采购员</el-radio>
          </el-radio-group>
        </el-form-item>

        <el-button class="register-button" type="primary" :loading="loading" @click="submit">
          提交申请
        </el-button>
      </el-form>

      <div class="register-footer">
        已有账号？<router-link to="/login">返回登录</router-link>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '../api/request'

const router = useRouter()

const formRef = ref()
const loading = ref(false)

const form = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  realName: '',
  phone: '',
  appliedRole: 'SUPPLIER'
})

function checkConfirm(rule, value, callback) {
  if (value !== form.password) {
    callback(new Error('两次输入的密码不一致'))
  } else {
    callback()
  }
}

const rules = {
  username: [
    { required: true, message: '请输入账号', trigger: 'blur' },
    { min: 4, max: 20, message: '账号长度需在 4-20 位之间', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]+$/, message: '只能包含字母、数字和下划线', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { pattern: /^(?=.*[A-Za-z])(?=.*\d).{6,}$/, message: '至少 6 位，且同时包含字母和数字', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再输入一次密码', trigger: 'blur' },
    { validator: checkConfirm, trigger: 'blur' }
  ],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  phone: [{ pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  appliedRole: [{ required: true, message: '请选择注册身份', trigger: 'change' }]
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
    await request.post('/auth/register', {
      username: form.username,
      password: form.password,
      realName: form.realName,
      phone: form.phone || null,
      appliedRole: form.appliedRole
    })
    ElMessage.success('注册申请已提交，等待管理员审核')
    router.replace('/login')
  } catch (e) {
    // 失败原因由请求拦截器统一提示
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.register-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  padding: 24px 0;
  background: linear-gradient(135deg, #304156 0%, #4a5f7a 100%);
}

.register-card {
  width: 380px;
  padding: 8px 4px 4px;
}

.register-title {
  font-size: 20px;
  font-weight: 600;
  color: #304156;
  text-align: center;
}

.register-subtitle {
  margin: 6px 0 18px;
  font-size: 12px;
  color: #8a99ab;
  text-align: center;
}

.register-button {
  width: 100%;
  margin-top: 4px;
}

.register-footer {
  margin-top: 18px;
  font-size: 13px;
  color: #8a99ab;
  text-align: center;
}

.register-footer a {
  color: #409eff;
  text-decoration: none;
}
</style>
