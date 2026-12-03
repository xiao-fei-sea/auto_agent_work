<template>
  <div class="app-header">
    <span class="header-title">{{ pageTitle }}</span>
    <div class="header-right">
      <!-- 通知占位（W6.2 接入 SSE 消息） -->
      <el-badge :value="0" class="header-notice">
        <el-icon :size="18"><Bell /></el-icon>
      </el-badge>
      <el-dropdown @command="onCommand">
        <span class="header-user">
          <el-avatar :size="28" class="header-avatar">{{ avatarText }}</el-avatar>
          <span class="header-name">{{ userStore.displayName }}</span>
          <el-icon><ArrowDown /></el-icon>
        </span>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="logout">退出登录</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowDown, Bell } from '@element-plus/icons-vue'
import { useUserStore } from '../stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const pageTitle = computed(() => route.meta.title || '工作台')
const avatarText = computed(() => (userStore.displayName || 'U').slice(0, 1))

function onCommand(command) {
  if (command === 'logout') {
    userStore.logout()
    router.replace('/login')
  }
}
</script>

<style scoped>
.app-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  height: 100%;
}

.header-title {
  font-size: 16px;
  font-weight: 600;
  color: #1f2937;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 20px;
}

.header-notice {
  cursor: pointer;
}

.header-user {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  color: #374151;
}

.header-avatar {
  background: #409eff;
  color: #fff;
  font-size: 13px;
}
</style>
