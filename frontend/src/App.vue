<template>
  <el-container class="layout">
    <el-header class="header">
      <span class="brand">食品供货订单管理</span>
      <span class="hint">前端骨架</span>
    </el-header>
    <el-main>
      <router-view />
    </el-main>
  </el-container>
</template>

<style>
body {
  margin: 0;
  background: #f5f7fa;
  font-family: "Microsoft YaHei", system-ui, -apple-system, sans-serif;
}

.layout {
  min-height: 100vh;
}

.header {
  display: flex;
  align-items: center;
  gap: 12px;
  background: #304156;
  color: #fff;
}

.brand {
  font-size: 17px;
  letter-spacing: 1px;
}

.hint {
  font-size: 12px;
  color: #9fb0c4;
}
</style>
