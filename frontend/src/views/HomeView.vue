<template>
  <el-card class="probe" shadow="never">
    <template #header>
      <div class="probe-header">
        <span>接口连通性自检</span>
        <el-button size="small" :loading="loading" @click="check">重新检查</el-button>
      </div>
    </template>

    <el-descriptions :column="1" border>
      <el-descriptions-item label="后端">{{ health.status || '-' }}</el-descriptions-item>
      <el-descriptions-item label="数据库">{{ health.database || '-' }}</el-descriptions-item>
      <el-descriptions-item label="检查时间">{{ health.timestamp || '-' }}</el-descriptions-item>
    </el-descriptions>

    <el-alert
      v-if="error"
      class="probe-error"
      :title="error"
      type="error"
      :closable="false"
      show-icon
    />
  </el-card>
</template>

<script setup>
import { onMounted, ref } from 'vue'

const health = ref({})
const error = ref('')
const loading = ref(false)

async function check() {
  loading.value = true
  error.value = ''
  try {
    const response = await fetch('/api/health')
    const body = await response.json()
    if (body.code === 200) {
      health.value = body.data
    } else {
      error.value = body.message || '接口返回异常'
    }
  } catch (e) {
    error.value = '连不上后端，确认服务是否跑在 8080'
  } finally {
    loading.value = false
  }
}

onMounted(check)
</script>

<style scoped>
.probe {
  max-width: 520px;
}

.probe-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.probe-error {
  margin-top: 16px;
}
</style>
