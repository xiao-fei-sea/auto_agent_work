<template>
  <div v-loading="loading" class="detail-panel">
    <template v-if="detail">
      <div class="panel-head">
        <div class="head-left">
          <span class="head-title">执行 {{ detail.executionNo }}</span>
          <el-tag :type="statusTagType(detail.status)">{{ statusText(detail.status) }}</el-tag>
        </div>
        <div class="head-actions">
          <el-button size="small" @click="load">刷新</el-button>
          <template v-if="canConfirm">
            <el-button size="small" type="primary" @click="openConfirm(true)">确认继续</el-button>
            <el-button size="small" type="danger" plain @click="openConfirm(false)">拒绝执行</el-button>
          </template>
          <el-button v-if="canCancel" size="small" type="danger" @click="handleCancel">取消执行</el-button>
        </div>
      </div>

      <el-descriptions :column="3" border class="overview">
        <el-descriptions-item label="原始需求" :span="3">{{ detail.userRequest }}</el-descriptions-item>
        <el-descriptions-item label="计划目标" :span="3">{{ detail.goal || '-' }}</el-descriptions-item>
        <el-descriptions-item label="步骤统计">
          {{ detail.successSteps || 0 }}/{{ detail.totalSteps || 0 }} 成功
        </el-descriptions-item>
        <el-descriptions-item label="失败步骤">{{ detail.failedSteps || 0 }}</el-descriptions-item>
        <el-descriptions-item label="总耗时">{{ formatDuration(detail) }}</el-descriptions-item>
        <el-descriptions-item label="发起时间">{{ detail.createTime || '-' }}</el-descriptions-item>
        <el-descriptions-item label="开始时间">{{ detail.startTime || '-' }}</el-descriptions-item>
        <el-descriptions-item label="结束时间">{{ detail.endTime || '-' }}</el-descriptions-item>
        <el-descriptions-item label="结果提示" :span="3">{{ detail.message || '-' }}</el-descriptions-item>
      </el-descriptions>

      <!-- Agent 分配：按 Agent 类型汇总步骤数（W6.3.4） -->
      <div class="agent-summary">
        <span class="summary-label">Agent 分配</span>
        <el-tag
          v-for="item in agentSummary"
          :key="item.agentType"
          class="agent-tag"
          :type="item.failed ? 'danger' : 'info'"
        >
          {{ item.agentType }}：{{ item.success }}/{{ item.total }}
        </el-tag>
        <span v-if="!agentSummary.length" class="summary-empty">暂无步骤</span>
      </div>

      <el-table :data="detail.steps || []" border class="step-table" row-key="id">
        <el-table-column type="expand">
          <template #default="{ row }">
            <div class="expand-box">
              <div class="expand-block">
                <div class="block-title">依赖步骤</div>
                <div class="block-text">{{ (row.dependsOn || []).join('、') || '无（可并行执行）' }}</div>
              </div>
              <div class="expand-block">
                <div class="block-title">步骤输出</div>
                <pre class="json-box">{{ formatJson(row.data) }}</pre>
              </div>
              <div v-if="row.toolCalls && row.toolCalls.length" class="expand-block">
                <div class="block-title">工具调用</div>
                <el-table :data="row.toolCalls" border size="small">
                  <el-table-column prop="toolName" label="工具" width="150" />
                  <el-table-column label="状态" width="90">
                    <template #default="{ row: call }">
                      <el-tag size="small" :type="call.status === 'SUCCESS' ? 'success' : 'danger'">
                        {{ call.status }}
                      </el-tag>
                    </template>
                  </el-table-column>
                  <el-table-column label="耗时" width="90">
                    <template #default="{ row: call }">{{ call.duration == null ? '-' : `${call.duration}ms` }}</template>
                  </el-table-column>
                  <el-table-column label="请求参数" min-width="200">
                    <template #default="{ row: call }">
                      <pre class="json-box small">{{ formatJson(call.requestParams) }}</pre>
                    </template>
                  </el-table-column>
                  <el-table-column label="响应/错误" min-width="200">
                    <template #default="{ row: call }">
                      <pre class="json-box small">{{ call.errorMessage || formatJson(call.responseData) }}</pre>
                    </template>
                  </el-table-column>
                </el-table>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="stepNo" label="#" width="50" />
        <el-table-column prop="agentType" label="Agent" width="110" />
        <el-table-column prop="actionType" label="动作" width="150" />
        <el-table-column prop="description" label="步骤说明" min-width="200" show-overflow-tooltip />
        <el-table-column label="状态" width="110">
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
        <el-table-column prop="message" label="结果" min-width="180" show-overflow-tooltip />
      </el-table>
    </template>

    <!-- 人工确认（W6.3.6） -->
    <el-dialog v-model="confirmVisible" :title="confirmApproved ? '确认继续执行' : '拒绝执行'" width="460px">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        :title="confirmApproved ? '确认后该敏感步骤将继续执行' : '拒绝后该步骤与执行将被取消，下游步骤跳过'"
        class="confirm-alert"
      />
      <el-form label-width="80px">
        <el-form-item label="确认备注">
          <el-input v-model="confirmRemark" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="confirmVisible = false">取消</el-button>
        <el-button
          :type="confirmApproved ? 'primary' : 'danger'"
          :loading="confirming"
          @click="submitConfirm"
        >
          {{ confirmApproved ? '确认执行' : '确认拒绝' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { cancelExecution, confirmExecution, executionDetail } from '../../../api/agent'

const props = defineProps({
  executionId: {
    type: [Number, String],
    default: null
  }
})

const emit = defineEmits(['updated'])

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

const detail = ref(null)
const loading = ref(false)
const confirmVisible = ref(false)
const confirmApproved = ref(true)
const confirmRemark = ref('')
const confirming = ref(false)

const canConfirm = computed(() => detail.value?.status === 'WAITING_CONFIRM')
const canCancel = computed(() => ['PENDING', 'RUNNING', 'WAITING_CONFIRM'].includes(detail.value?.status))

const agentSummary = computed(() => {
  const map = new Map()
  for (const step of detail.value?.steps || []) {
    const key = step.agentType || '-'
    const item = map.get(key) || { agentType: key, total: 0, success: 0, failed: 0 }
    item.total += 1
    if (step.status === 'SUCCESS') {
      item.success += 1
    }
    if (step.status === 'FAILED') {
      item.failed += 1
    }
    map.set(key, item)
  }
  return Array.from(map.values())
})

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

function toTime(value) {
  if (!value) {
    return null
  }
  const time = new Date(String(value).replace(' ', 'T')).getTime()
  return Number.isNaN(time) ? null : time
}

function formatDuration(row) {
  const start = toTime(row?.startTime)
  const end = toTime(row?.endTime)
  if (start == null || end == null) {
    return '-'
  }
  const ms = Math.max(0, end - start)
  return ms >= 1000 ? `${(ms / 1000).toFixed(1)}s` : `${ms}ms`
}

function formatJson(value) {
  if (value == null || value === '') {
    return '-'
  }
  if (typeof value === 'string') {
    try {
      return JSON.stringify(JSON.parse(value), null, 2)
    } catch (e) {
      return value
    }
  }
  return JSON.stringify(value, null, 2)
}

async function load() {
  if (!props.executionId) {
    detail.value = null
    return
  }
  loading.value = true
  try {
    const res = await executionDetail(props.executionId)
    detail.value = res.data
  } catch (e) {
    detail.value = null
  } finally {
    loading.value = false
  }
}

function openConfirm(approved) {
  confirmApproved.value = approved
  confirmRemark.value = ''
  confirmVisible.value = true
}

async function submitConfirm() {
  confirming.value = true
  try {
    await confirmExecution(props.executionId, {
      confirmed: confirmApproved.value,
      remark: confirmRemark.value || undefined
    })
    ElMessage.success(confirmApproved.value ? '已确认，继续执行' : '已拒绝，执行取消')
    confirmVisible.value = false
    await load()
    emit('updated')
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    confirming.value = false
  }
}

async function handleCancel() {
  try {
    await ElMessageBox.confirm('确定取消该执行吗？未执行步骤将置为跳过', '取消执行', { type: 'warning' })
    await cancelExecution(props.executionId)
    ElMessage.success('已取消执行')
    await load()
    emit('updated')
  } catch (e) {
    // 取消或请求失败
  }
}

watch(() => props.executionId, load, { immediate: true })

defineExpose({ load })
</script>

<style scoped>
.detail-panel {
  min-height: 200px;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.head-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.head-title {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}

.overview {
  margin-bottom: 12px;
}

.agent-summary {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.summary-label {
  font-size: 13px;
  color: #606266;
}

.summary-empty {
  font-size: 13px;
  color: #909399;
}

.step-table {
  margin-top: 4px;
}

.expand-box {
  padding: 4px 16px 8px;
}

.expand-block {
  margin-bottom: 10px;
}

.block-title {
  font-size: 13px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 4px;
}

.block-text {
  font-size: 13px;
  color: #606266;
}

.json-box {
  margin: 0;
  padding: 8px 10px;
  background: #f5f7fa;
  border-radius: 4px;
  font-size: 12px;
  color: #606266;
  max-height: 220px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.json-box.small {
  max-height: 140px;
  padding: 6px 8px;
}

.confirm-alert {
  margin-bottom: 12px;
}
</style>
