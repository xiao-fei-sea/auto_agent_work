<template>
  <div class="page-container">
    <el-card shadow="never" class="welcome">
      <div class="welcome-title">你好，{{ userStore.displayName }}</div>
      <div class="welcome-sub">
        {{ today }} · 今天有 {{ stats.overdueCount || 0 }} 项任务已逾期，记得优先处理
      </div>
    </el-card>

    <el-row :gutter="16" class="cards">
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-label">我的待办</div>
          <div class="stat-value">{{ stats.todoCount ?? '-' }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-label">已完成</div>
          <div class="stat-value success">{{ stats.doneCount ?? '-' }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-label">逾期任务</div>
          <div class="stat-value danger">{{ stats.overdueCount ?? '-' }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-label">本周日程</div>
          <div class="stat-value">{{ stats.weekScheduleCount ?? '-' }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <el-col :span="14">
        <el-card shadow="never" class="panel">
          <template #header>
            <div class="panel-header">
              <span>最近动态</span>
              <el-button link type="primary" @click="router.push('/task')">查看任务</el-button>
            </div>
          </template>
          <el-empty v-if="!stats.recentActivities || !stats.recentActivities.length" description="暂无动态" />
          <el-timeline v-else>
            <el-timeline-item
              v-for="item in stats.recentActivities"
              :key="item.id"
              :timestamp="item.operationTime"
              placement="top"
            >
              <strong>{{ item.operatorName }}</strong>
              <span class="op">{{ operationText(item.operationType) }}</span>
              <div class="content">{{ item.content }}</div>
            </el-timeline-item>
          </el-timeline>
        </el-card>
      </el-col>
      <el-col :span="10">
        <el-card shadow="never" class="panel">
          <template #header>
            <div class="panel-header">
              <span>部门完成率</span>
            </div>
          </template>
          <div class="rate-box">
            <el-progress
              type="dashboard"
              :percentage="stats.deptCompletionRate || 0"
              :width="150"
              :stroke-width="12"
            />
            <div class="rate-text">
              部门任务：{{ stats.deptTaskDone || 0 }} / {{ stats.deptTaskTotal || 0 }} 已完成
            </div>
          </div>
          <div class="quick">
            <el-button type="primary" plain @click="router.push('/task')">新建任务</el-button>
            <el-button type="success" plain @click="router.push('/schedule')">安排日程</el-button>
            <el-button plain @click="router.push('/file')">上传文件</el-button>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

import { getDashboardStats } from '../../api/stats'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const userStore = useUserStore()
const stats = ref({})

const today = new Date().toLocaleDateString('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric',
  weekday: 'long'
})

function operationText(type) {
  return (
    {
      CREATE: ' 创建了任务',
      UPDATE: ' 更新了任务',
      ASSIGN: ' 分配了任务',
      STATUS: ' 更新了任务状态',
      COMMENT: ' 评论了任务',
      DELETE: ' 删除了任务'
    }[type] || ' 操作了任务'
  )
}

onMounted(async () => {
  try {
    const res = await getDashboardStats()
    stats.value = res.data
  } catch (e) {
    stats.value = {}
  }
})
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.welcome {
  margin-bottom: 16px;
  background: linear-gradient(135deg, #bde557 0%, #6d84a9 100%);
  border: none;
}

.welcome-title {
  font-size: 20px;
  font-weight: 600;
  color: #fff;
}

.welcome-sub {
  margin-top: 6px;
  color: #d1d5db;
  font-size: 13px;
}

.cards {
  margin-bottom: 16px;
}

.stat-card {
  text-align: center;
}

.stat-label {
  color: #6b7280;
  font-size: 13px;
}

.stat-value {
  margin-top: 8px;
  font-size: 28px;
  font-weight: 600;
  color: #1f2937;
}

.stat-value.success {
  color: #67c23a;
}

.stat-value.danger {
  color: #f56c6c;
}

.panel-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.op {
  margin-left: 6px;
  color: #6b7280;
  font-size: 13px;
}

.content {
  margin-top: 4px;
  color: #4b5563;
  font-size: 13px;
}

.rate-box {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

.rate-text {
  color: #6b7280;
  font-size: 13px;
}

.quick {
  margin-top: 20px;
  display: flex;
  justify-content: center;
  gap: 8px;
  flex-wrap: wrap;
}
</style>
