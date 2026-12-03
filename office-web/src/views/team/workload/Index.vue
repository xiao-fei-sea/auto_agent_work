<template>
  <div class="page-container">
    <el-card shadow="never">
      <h3 class="title">部门成员任务量</h3>
      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="userName" label="成员" width="160" />
        <el-table-column prop="total" label="任务总数" width="120" />
        <el-table-column prop="done" label="已完成" width="120" />
        <el-table-column prop="pending" label="待办" width="120" />
        <el-table-column prop="overdue" label="逾期" width="120">
          <template #default="{ row }">
            <span :class="{ danger: row.overdue > 0 }">{{ row.overdue }}</span>
          </template>
        </el-table-column>
        <el-table-column label="完成率" min-width="200">
          <template #default="{ row }">
            <el-progress :percentage="rate(row)" :stroke-width="10" />
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'

import { getWorkload } from '../../../api/stats'

const loading = ref(false)
const rows = ref([])

function rate(row) {
  if (!row.total) return 0
  return Math.round((row.done / row.total) * 100)
}

onMounted(async () => {
  loading.value = true
  try {
    const res = await getWorkload()
    rows.value = res.data
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.title {
  margin: 0 0 16px;
  font-size: 16px;
  color: #1f2937;
}

.danger {
  color: #f56c6c;
  font-weight: 600;
}
</style>
