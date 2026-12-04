<template>
  <el-container class="layout">
    <el-aside width="220px" class="layout-aside">
      <AppSidebar />
    </el-aside>
    <el-container>
      <el-header class="layout-header" height="56px">
        <AppHeader />
      </el-header>
      <el-main class="layout-main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import AppSidebar from '../components/AppSidebar.vue'
import AppHeader from '../components/AppHeader.vue'
</script>

<style scoped>
.layout {
  height: 100vh;
  background: #f5f5f7;
}

.layout-aside {
  background: #ffffff;
  border-right: 1px solid rgba(0, 0, 0, 0.06);
}

.layout-header {
  display: flex;
  align-items: center;
  padding: 0 20px;
  height: 56px;
  background: rgba(255, 255, 255, 0.85);
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
  border-bottom: 1px solid rgba(0, 0, 0, 0.06);
}

.layout-main {
  background: #f5f5f7;
  overflow: auto;
  padding: 24px;
}
</style>
