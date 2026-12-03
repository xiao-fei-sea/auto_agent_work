<template>
  <div class="page-container">
    <el-card shadow="never">
      <div class="detail-header">
        <el-button link type="primary" @click="goBack">← 返回执行中心</el-button>
        <span class="detail-tip">执行编号 #{{ executionId }}</span>
      </div>
      <execution-detail-panel :execution-id="executionId" />
    </el-card>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import ExecutionDetailPanel from './ExecutionDetailPanel.vue'

const route = useRoute()
const router = useRouter()

const executionId = computed(() => route.params.id)

function goBack() {
  router.push('/ai/center')
}
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.detail-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.detail-tip {
  font-size: 12px;
  color: #909399;
}
</style>
