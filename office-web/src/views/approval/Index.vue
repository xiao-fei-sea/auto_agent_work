<template>
  <div class="page-container">
    <el-card shadow="never">
      <el-tabs v-model="activeTab" @tab-change="handleTabChange">
        <el-tab-pane label="我的申请" name="mine" />
        <el-tab-pane label="待我审批" name="todo" />
        <el-tab-pane label="审批记录" name="record" />
      </el-tabs>

      <div class="toolbar">
        <el-select v-if="activeTab === 'mine'" v-model="status" clearable placeholder="全部状态" style="width: 140px" @change="load">
          <el-option label="审批中" value="RUNNING" />
          <el-option label="已通过" value="APPROVED" />
          <el-option label="已驳回" value="REJECTED" />
        </el-select>
        <el-button type="primary" @click="openSubmit">提交申请</el-button>
        <el-button @click="load">刷新</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="approvalNo" label="审批编号" width="190" />
        <el-table-column label="类型" width="110">
          <template #default="{ row }">{{ typeText(row.processType) }}</template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
        <el-table-column prop="applicantName" label="申请人" width="110" />
        <el-table-column prop="currentApproverName" label="审批人" width="110" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="applyTime" label="申请时间" width="170" />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <template v-if="activeTab === 'todo' && row.status === 'RUNNING'">
              <el-button link type="success" @click="openHandle(row, true)">通过</el-button>
              <el-button link type="danger" @click="openHandle(row, false)">驳回</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        class="pager"
        layout="total, prev, pager, next"
        :total="total"
        :page-size="pageSize"
        :current-page="pageNum"
        @current-change="handlePageChange"
      />
    </el-card>

    <!-- 提交申请 -->
    <el-dialog v-model="submitVisible" title="提交审批申请" width="520px">
      <el-form :model="submitForm" label-width="90px">
        <el-form-item label="流程类型">
          <el-select v-model="submitForm.processType" style="width: 100%">
            <el-option label="任务审批" value="TASK" />
            <el-option label="请假审批" value="LEAVE" />
            <el-option label="文件发布审批" value="FILE_PUBLISH" />
          </el-select>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="submitForm.title" maxlength="200" show-word-limit />
        </el-form-item>
        <el-form-item label="申请说明">
          <el-input v-model="submitForm.content" type="textarea" :rows="4" maxlength="2000" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="submitVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="doSubmit">提交</el-button>
      </template>
    </el-dialog>

    <!-- 审批详情 -->
    <el-drawer v-model="detailVisible" title="审批详情" size="480px">
      <el-descriptions v-if="detail" :column="1" border>
        <el-descriptions-item label="审批编号">{{ detail.approvalNo }}</el-descriptions-item>
        <el-descriptions-item label="流程类型">{{ typeText(detail.processType) }}</el-descriptions-item>
        <el-descriptions-item label="标题">{{ detail.title }}</el-descriptions-item>
        <el-descriptions-item label="申请说明">{{ detail.content || '-' }}</el-descriptions-item>
        <el-descriptions-item label="申请人">{{ detail.applicantName }}</el-descriptions-item>
        <el-descriptions-item label="审批人">{{ detail.currentApproverName }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="statusTag(detail.status)">{{ statusText(detail.status) }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="审批意见">{{ detail.result || '-' }}</el-descriptions-item>
        <el-descriptions-item label="申请时间">{{ detail.applyTime }}</el-descriptions-item>
        <el-descriptions-item label="结束时间">{{ detail.finishTime || '-' }}</el-descriptions-item>
        <el-descriptions-item label="流程表单">
          <pre class="form-json">{{ formatJson(detail.formData) }}</pre>
        </el-descriptions-item>
      </el-descriptions>
    </el-drawer>

    <!-- 通过 / 驳回 -->
    <el-dialog v-model="handleVisible" :title="handleApproved ? '审批通过' : '审批驳回'" width="460px">
      <el-form label-width="80px">
        <el-form-item label="审批单">
          <span>{{ handleRow?.title }}</span>
        </el-form-item>
        <el-form-item label="审批意见">
          <el-input v-model="handleRemark" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="handleVisible = false">取消</el-button>
        <el-button :type="handleApproved ? 'success' : 'danger'" :loading="handling" @click="doHandle">
          确认{{ handleApproved ? '通过' : '驳回' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'

import {
  approvalDetail,
  approveApproval,
  doneApprovals,
  myApprovals,
  rejectApproval,
  submitApproval,
  todoApprovals
} from '../../api/approval'

const route = useRoute()

const activeTab = ref(route.meta.approvalTab || 'mine')
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const status = ref('')

const submitVisible = ref(false)
const submitting = ref(false)
const submitForm = ref({ processType: 'TASK', title: '', content: '' })

const detailVisible = ref(false)
const detail = ref(null)

const handleVisible = ref(false)
const handling = ref(false)
const handleApproved = ref(true)
const handleRow = ref(null)
const handleRemark = ref('')

const TYPE_TEXT = { TASK: '任务审批', LEAVE: '请假审批', FILE_PUBLISH: '文件发布审批' }
const STATUS_TEXT = { RUNNING: '审批中', APPROVED: '已通过', REJECTED: '已驳回', CANCELLED: '已取消' }

function typeText(type) {
  return TYPE_TEXT[type] || type
}

function statusText(value) {
  return STATUS_TEXT[value] || value
}

function statusTag(value) {
  if (value === 'APPROVED') return 'success'
  if (value === 'REJECTED') return 'danger'
  if (value === 'RUNNING') return 'warning'
  return 'info'
}

function formatJson(value) {
  if (!value || Object.keys(value).length === 0) return '-'
  return JSON.stringify(value, null, 2)
}

async function load() {
  loading.value = true
  try {
    const params = { pageNum: pageNum.value, pageSize: pageSize.value }
    let res
    if (activeTab.value === 'todo') {
      res = await todoApprovals(params)
    } else if (activeTab.value === 'record') {
      res = await doneApprovals(params)
    } else {
      res = await myApprovals({ ...params, status: status.value || undefined })
    }
    rows.value = res.data?.list || []
    total.value = res.data?.total || 0
  } finally {
    loading.value = false
  }
}

function handleTabChange(name) {
  pageNum.value = 1
  load()
}

function handlePageChange(page) {
  pageNum.value = page
  load()
}

function openSubmit() {
  submitForm.value = { processType: 'TASK', title: '', content: '' }
  submitVisible.value = true
}

async function doSubmit() {
  if (!submitForm.value.title.trim()) {
    ElMessage.warning('请填写申请标题')
    return
  }
  submitting.value = true
  try {
    await submitApproval(submitForm.value)
    ElMessage.success('提交成功，等待审批')
    submitVisible.value = false
    activeTab.value = 'mine'
    pageNum.value = 1
    await load()
  } finally {
    submitting.value = false
  }
}

async function openDetail(row) {
  const res = await approvalDetail(row.id)
  detail.value = res.data
  detailVisible.value = true
}

function openHandle(row, approved) {
  handleRow.value = row
  handleApproved.value = approved
  handleRemark.value = ''
  handleVisible.value = true
}

async function doHandle() {
  handling.value = true
  try {
    const payload = { remark: handleRemark.value }
    if (handleApproved.value) {
      await approveApproval(handleRow.value.id, payload)
      ElMessage.success('已通过')
    } else {
      await rejectApproval(handleRow.value.id, payload)
      ElMessage.success('已驳回')
    }
    handleVisible.value = false
    await load()
  } finally {
    handling.value = false
  }
}

watch(
  () => route.meta.approvalTab,
  (tab) => {
    if (tab && tab !== activeTab.value) {
      activeTab.value = tab
      pageNum.value = 1
      load()
    }
  }
)

onMounted(load)
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.toolbar {
  display: flex;
  gap: 12px;
  margin-bottom: 12px;
}

.pager {
  margin-top: 12px;
  justify-content: flex-end;
}

.form-json {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 12px;
  color: #4b5563;
}
</style>
