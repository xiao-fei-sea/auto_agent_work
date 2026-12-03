<template>
  <div class="sidebar">
    <div class="sidebar-logo">智能办公平台</div>
    <el-scrollbar>
      <el-menu
        :default-active="$route.path"
        router
        background-color="#fff"
        text-color="#374151"
        active-text-color="#409eff"
      >
        <template v-for="group in visibleMenu" :key="group.title">
          <!-- 顶级菜单（工作台） -->
          <el-menu-item v-if="group.path" :index="group.path">
            <span>{{ group.title }}</span>
          </el-menu-item>
          <!-- 分组子菜单：仅当组内有可见项时渲染 -->
          <el-sub-menu v-else-if="group.children.length" :index="group.title">
            <template #title>{{ group.title }}</template>
            <el-menu-item v-for="item in group.children" :key="item.path" :index="item.path">
              {{ item.title }}
            </el-menu-item>
          </el-sub-menu>
        </template>
      </el-menu>
    </el-scrollbar>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { menuTree } from '../router/menu'
import { useUserStore } from '../stores/user'

const userStore = useUserStore()

/**
 * 按权限点过滤菜单（W1.4.3）：
 * 无 permission 的项始终可见；分组内全部不可见时整组隐藏。
 */
const visibleMenu = computed(() =>
  menuTree.map((group) => {
    if (group.path) {
      return !group.permission || userStore.hasPermission(group.permission) ? group : null
    }
    const children = (group.children || []).filter(
      (item) => !item.permission || userStore.hasPermission(item.permission)
    )
    return children.length ? { ...group, children } : null
  }).filter(Boolean)
)
</script>

<style scoped>
.sidebar {
  display: flex;
  flex-direction: column;
  height: 100%;
}

.sidebar-logo {
  padding: 16px;
  font-size: 16px;
  font-weight: 600;
  color: #1f2937;
  text-align: center;
  border-bottom: 1px solid #e5e7eb;
}

.sidebar :deep(.el-menu) {
  border-right: none;
}
</style>
