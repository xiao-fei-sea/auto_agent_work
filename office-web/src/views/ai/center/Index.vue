<template>
  <div class="page-container">
    <el-card shadow="never">
      <div class="toolbar">
        <el-select v-model="query.status" clearable placeholder="全部状态" style="width: 150px" @change="handleSearch">
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-input
          v-model="query.keyword"
          clearable
          placeholder="执行编号或需求关键字"
          style="width: 240px"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        />
        <el-button type="primary" @click="handleSearch">查询</el-button>
        <el-button @click="load">刷新</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="executionNo" label="执行编号" width="190" />
        <el-table-column prop="userRequest" label="原始需求" min-width="240" show-overflow-tooltip />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="步骤" width="100">
          <template #default="{ row }">{{ row.successSteps || 0 }}/{{ row.totalSteps || 0 }}</template>
        </el-table-column>
        <el-table-column label="耗时" width="100">
          <template #default="{ row }">{{ formatDuration(row) }}</template>
        </el-table-column>
        <el-table-column prop="createTime" label="发起时间" width="170" />
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button
              v-if="canCancel(row.status)"
              link
              type="danger"
              @click="handleCancel(row)"
            >
              取消
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        class="pager"
        layout="total, prev, pager, next"
        :total="total"
        :page-size="query.pageSize"
        :current-page="query.pageNum"
        @current-change="handlePageChange"
      />
    </el-card>

    <!-- 执行详情（W6.3.3 基础版，W6.3.4 完善为监控面板） -->
    <el-drawer v-model="detailVisible" title="执行详情" size="720px">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <el-descriptions :column="2" border>
            <el-descriptions-item label="执行编号">{{ detail.executionNo }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="statusTagType(detail.status)">{{ statusText(detail.status) }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="原始需求" :span="2">{{ detail.userRequest }}</el-descriptions-item>
            <el-descriptions-item label="计划目标" :span="2">{{ detail.goal || '-' }}</el-descriptions-item>
            <el-descriptions-item label="步骤统计">
              {{ detail.successSteps || 0 }}/{{ detail.totalSteps || 0 }} 成功，失败 {{ detail.failedSteps || 0 }}
            </el-descriptions-item>
            <el-descriptions-item label="耗时">{{ formatDuration(detail) }}</el-descriptions-item>
            <el-descriptions-item label="发起时间">{{ detail.createTime || '-' }}</el-descriptions-item>
            <el-descriptions-item label="结束时间">{{ detail.endTime || '-' }}</el-descriptions-item>
            <el-descriptions-item label="结果提示" :span="2">{{ detail.message || '-' }}</el-descriptions-item>
          </el-descriptions>

          <el-table :data="detail.steps || []" border class="step-table">
            <el-table-column prop="stepNo" label="#" width="50" />
            <el-table-column prop="agentType" label="Agent" width="110" />
            <el-table-column prop="actionType" label="动作" width="140" />
            <el-table-column prop="description" label="步骤说明" min-width="180" show-overflow-tooltip />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="statusTagType(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="重试" width="70">
              <template #default="{ row }">{{ row.retryCount || 0 }}</template>
            </el-table-column>
            <el-table-column label="耗时" width="90">
              <template #default="{ row }">{{ row.duration == null ? '-' : `${row.duration}ms` }}</template>
            </el-table-column>
          </el-table>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { cancelExecution, executionDetail, executionPage } from '../../../api/agent'

const statusOptions = [
  { label: '待执行', value: 'PENDING' },
  { label: '执行中', value: 'RUNNING' },
  { label: '等待确认', value: 'WAITING_CONFIRM' },
  { label: '执行成功', value: 'SUCCESS' },
  { label: '执行失败', value: 'FAILED' },
  { label: '已取消', value: 'CANCELLED' },
  { label: '重试中', value: 'RETRYING' },
  { label: '已跳过', value: 'SKIPPED' }
]

const STATUS_TEXT = {
  PENDING: '待执行',
  RUNNING: '执行中',
  SUCCESS: '执行成功',
  FAILED: '执行失败',
  SKIPPED: '已跳过',
  CANCELLED: '已取消',
  WAITING_CONFIRM: '等待确认',
  RETRYING: '重试中'
}

const query = reactive({ pageNum: 1, pageSize: 10, status: '', keyword: '' })
const rows = ref([])
const total = ref(0)
const loading = ref(false)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

function statusText(status) {
  return STATUS_TEXT[status] || status || '-'
}

function statusTagType(status) {
  if (status === 'SUCCESS') return 'success'
  if (status === 'FAILED') return 'danger'
  if (status === 'CANCELLED' || status === 'SKIPPED') return 'info'
  if (status === 'PENDING' || status === 'RUNNING' || status === 'WAITING_CONFIRM' || status === 'RETRYING') {
    return 'warning'
  }
  return ''
}

function canCancel(status) {
  return ['PENDING', 'RUNNING', 'WAITING_CONFIRM'].includes(status)
}

function toTime(value) {
  if (!value) {
    return null
  }
  const time = new Date(String(value).replace(' ', 'T')).getTime()
  return Number.isNaN(time) ? null : time
}

function formatDuration(row) {
  if (!row) {
    return '-'
  }
  const start = toTime(row.startTime)
  const end = toTime(row.endTime)
  if (start == null || end == null) {
    return '-'
  }
  const ms = Math.max(0, end - start)
  return ms >= 1000 ? `${(ms / 1000).toFixed(1)}s` : `${ms}ms`
}

async function load() {
  loading.value = true
  try {
    const res = await executionPage({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      status: query.status || undefined,
      keyword: query.keyword || undefined
    })
    rows.value = res.data.list || []
    total.value = res.data.total || 0
  } catch (e) {
    // 请求拦截器已统一提示
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.pageNum = 1
  load()
}

function handlePageChange(page) {
  query.pageNum = page
  load()
}

async function openDetail(row) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    const res = await executionDetail(row.id)
    detail.value = res.data
  } catch (e) {
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

async function handleCancel(row) {
  try {
    await ElMessageBox.confirm(`确定取消执行「${row.executionNo}」吗？`, '取消执行', { type: 'warning' })
    await cancelExecution(row.id)
    ElMessage.success('已取消执行')
    load()
    if (detail.value && detail.value.id === row.id) {
      detailVisible.value = false
    }
  } catch (e) {
    // 取消或请求失败
  }
}

onMounted(load)
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.toolbar {
  display: flex;
  gap: 10px;
  margin-bottom: 14px;
}

.pager {
  margin-top: 14px;
  justify-content: flex-end;
}

.step-table {
  margin-top: 16px;
}
</style>
