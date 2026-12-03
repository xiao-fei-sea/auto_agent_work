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
}

.layout-aside {
  background: #fff;
  border-right: 1px solid #e5e7eb;
}

.layout-header {
  display: flex;
  align-items: center;
  padding: 0 16px;
  background: #fff;
  border-bottom: 1px solid #e5e7eb;
}

.layout-main {
  background: #f3f4f6;
  overflow: auto;
}
</style>
