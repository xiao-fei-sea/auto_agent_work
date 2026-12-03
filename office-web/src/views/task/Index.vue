<template>
  <div class="page-container">
    <el-card shadow="never">
      <div class="toolbar">
        <el-input v-model="query.title" placeholder="任务标题" clearable style="width: 180px" @keyup.enter="search" />
        <el-select v-model="query.status" placeholder="状态" clearable style="width: 130px">
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select v-model="query.priority" placeholder="优先级" clearable style="width: 120px">
          <el-option label="高" :value="2" />
          <el-option label="中" :value="1" />
          <el-option label="低" :value="0" />
        </el-select>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="截止开始"
          end-placeholder="截止结束"
          style="width: 240px"
        />
        <el-button type="primary" @click="search">查询</el-button>
        <el-button v-if="canCreate" type="success" @click="openCreate">新建任务</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border>
        <el-table-column prop="taskNo" label="任务编号" width="185" />
        <el-table-column prop="title" label="任务标题" min-width="200" show-overflow-tooltip />
        <el-table-column prop="assigneeName" label="负责人" width="110" />
        <el-table-column label="优先级" width="90">
          <template #default="{ row }">
            <el-tag :type="priorityType(row.priority)" size="small">{{ priorityText(row.priority) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="进度" width="150">
          <template #default="{ row }">
            <el-progress :percentage="row.progress || 0" :stroke-width="8" />
          </template>
        </el-table-column>
        <el-table-column label="截止时间" width="170">
          <template #default="{ row }">
            <span :class="{ overdue: row.overdue }">{{ row.deadline || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-if="canUpdate" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="canAssign" link type="primary" @click="openAssign(row)">分配</el-button>
            <el-dropdown v-if="canUpdate" trigger="click" @command="(cmd) => onChangeStatus(row, cmd)">
              <el-button link type="warning" class="status-btn">状态</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-for="item in statusOptions" :key="item.value" :command="item.value">
                    {{ item.label }}
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
            <el-button v-if="canDelete" link type="danger" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        class="pagination"
        v-model:current-page="query.pageNum"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadPage"
        @size-change="search"
      />
    </el-card>

    <!-- 新建 / 编辑 -->
    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑任务' : '新建任务'" width="560px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="任务标题" prop="title">
          <el-input v-model="form.title" maxlength="200" />
        </el-form-item>
        <el-form-item label="任务描述">
          <el-input v-model="form.description" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="负责人" prop="assigneeId">
          <el-select v-model="form.assigneeId" filterable placeholder="请选择负责人" style="width: 100%">
            <el-option
              v-for="user in userOptions"
              :key="user.id"
              :label="user.realName || user.username"
              :value="user.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-radio-group v-model="form.priority">
            <el-radio :value="2">高</el-radio>
            <el-radio :value="1">中</el-radio>
            <el-radio :value="0">低</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="开始时间">
          <el-date-picker
            v-model="form.startTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="截止时间" prop="deadline">
          <el-date-picker
            v-model="form.deadline"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>

    <!-- 分配 -->
    <el-dialog v-model="assignVisible" title="分配任务" width="420px">
      <el-form label-width="80px">
        <el-form-item label="负责人">
          <el-select v-model="assignForm.assigneeId" filterable style="width: 100%">
            <el-option
              v-for="user in userOptions"
              :key="user.id"
              :label="user.realName || user.username"
              :value="user.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="assignVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onAssign">确定</el-button>
      </template>
    </el-dialog>

    <!-- 详情 -->
    <el-drawer v-model="detailVisible" title="任务详情" size="520px">
      <template v-if="detail">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="任务编号">{{ detail.taskNo }}</el-descriptions-item>
          <el-descriptions-item label="标题">{{ detail.title }}</el-descriptions-item>
          <el-descriptions-item label="描述">{{ detail.description || '-' }}</el-descriptions-item>
          <el-descriptions-item label="负责人">{{ detail.assigneeName }}（{{ detail.deptName || '-' }}）</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="statusType(detail.status)" size="small">{{ statusText(detail.status) }}</el-tag>
            <span class="progress-text">进度 {{ detail.progress }}%</span>
          </el-descriptions-item>
          <el-descriptions-item label="截止时间">{{ detail.deadline }}</el-descriptions-item>
        </el-descriptions>

        <h4>评论（{{ detail.comments ? detail.comments.length : 0 }}）</h4>
        <div v-for="item in detail.comments" :key="item.id" class="comment-item">
          <span class="comment-user">{{ item.userName }}</span>
          <span class="comment-time">{{ item.createTime }}</span>
          <div>{{ item.content }}</div>
        </div>
        <el-input v-model="newComment" placeholder="写下你的评论…" maxlength="500" class="comment-input">
          <template #append>
            <el-button :loading="saving" @click="onComment">发送</el-button>
          </template>
        </el-input>

        <h4>操作记录</h4>
        <el-timeline>
          <el-timeline-item
            v-for="item in detail.records"
            :key="item.id"
            :timestamp="item.operationTime"
            placement="top"
          >
            {{ item.operatorName }} · {{ item.operationType }}
            <div class="record-text">{{ item.newValue }}</div>
          </el-timeline-item>
        </el-timeline>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  assignTask,
  commentTask,
  createTask,
  deleteTask,
  getTask,
  pageTasks,
  updateTask,
  updateTaskStatus
} from '../../api/task'
import { pageUsers } from '../../api/user'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()
const canCreate = computed(() => userStore.hasPermission('task:create'))
const canUpdate = computed(() => userStore.hasPermission('task:update'))
const canAssign = computed(() => userStore.hasPermission('task:assign'))
const canDelete = computed(() => userStore.hasPermission('task:delete'))

const statusOptions = [
  { label: '待开始', value: 0 },
  { label: '进行中', value: 1 },
  { label: '已完成', value: 2 },
  { label: '已取消', value: 3 }
]

const loading = ref(false)
const saving = ref(false)
const rows = ref([])
const total = ref(0)
const userOptions = ref([])
const dateRange = ref([])

const query = reactive({ pageNum: 1, pageSize: 10, title: '', status: null, priority: null })

const dialogVisible = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  title: '',
  description: '',
  assigneeId: null,
  priority: 1,
  startTime: null,
  deadline: null
})

const rules = {
  title: [{ required: true, message: '请输入任务标题', trigger: 'blur' }],
  assigneeId: [{ required: true, message: '请选择负责人', trigger: 'change' }],
  deadline: [{ required: true, message: '请选择截止时间', trigger: 'change' }]
}

const assignVisible = ref(false)
const assignForm = reactive({ taskId: null, assigneeId: null })

const detailVisible = ref(false)
const detail = ref(null)
const newComment = ref('')

function priorityText(value) {
  return { 2: '高', 1: '中', 0: '低' }[value] ?? '-'
}

function priorityType(value) {
  return { 2: 'danger', 1: 'warning', 0: 'info' }[value] ?? 'info'
}

function statusText(value) {
  return statusOptions.find((item) => item.value === value)?.label ?? '-'
}

function statusType(value) {
  return { 0: 'info', 1: 'primary', 2: 'success', 3: 'danger' }[value] ?? 'info'
}

async function loadPage() {
  loading.value = true
  try {
    const res = await pageTasks({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      title: query.title || undefined,
      status: query.status ?? undefined,
      priority: query.priority ?? undefined,
      startDate: dateRange.value?.[0] || undefined,
      endDate: dateRange.value?.[1] || undefined
    })
    rows.value = res.data.list
    total.value = res.data.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNum = 1
  loadPage()
}

async function loadUsers() {
  try {
    const res = await pageUsers({ pageNum: 1, pageSize: 100 })
    userOptions.value = res.data.list
  } catch (e) {
    userOptions.value = []
  }
}

function openCreate() {
  Object.assign(form, {
    id: null,
    title: '',
    description: '',
    assigneeId: null,
    priority: 1,
    startTime: null,
    deadline: null
  })
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    title: row.title,
    description: row.description || '',
    assigneeId: row.assigneeId,
    priority: row.priority,
    startTime: row.startTime,
    deadline: row.deadline
  })
  dialogVisible.value = true
}

async function onSubmit() {
  await formRef.value.validate().catch(() => Promise.reject())
  saving.value = true
  try {
    const payload = {
      id: form.id,
      title: form.title,
      description: form.description || undefined,
      assigneeId: form.assigneeId,
      priority: form.priority,
      startTime: form.startTime || undefined,
      deadline: form.deadline,
      progress: form.id ? undefined : 0
    }
    if (form.id) {
      await updateTask(payload)
    } else {
      await createTask(payload)
    }
    ElMessage.success(form.id ? '修改成功' : '创建成功')
    dialogVisible.value = false
    loadPage()
  } finally {
    saving.value = false
  }
}

function openAssign(row) {
  assignForm.taskId = row.id
  assignForm.assigneeId = row.assigneeId
  assignVisible.value = true
}

async function onAssign() {
  if (!assignForm.assigneeId) {
    ElMessage.warning('请选择负责人')
    return
  }
  saving.value = true
  try {
    await assignTask(assignForm.taskId, assignForm.assigneeId)
    ElMessage.success('分配成功')
    assignVisible.value = false
    loadPage()
  } finally {
    saving.value = false
  }
}

async function onChangeStatus(row, status) {
  await updateTaskStatus(row.id, { status })
  ElMessage.success('状态已更新')
  loadPage()
}

async function openDetail(row) {
  detail.value = await getTask(row.id).then((res) => res.data)
  newComment.value = ''
  detailVisible.value = true
}

async function onComment() {
  if (!newComment.value.trim()) {
    ElMessage.warning('请输入评论内容')
    return
  }
  saving.value = true
  try {
    await commentTask(detail.value.id, newComment.value.trim())
    newComment.value = ''
    detail.value = await getTask(detail.value.id).then((res) => res.data)
    ElMessage.success('评论成功')
  } finally {
    saving.value = false
  }
}

async function onDelete(row) {
  await ElMessageBox.confirm(`确定删除任务「${row.title}」吗？`, '提示', { type: 'warning' }).catch(() =>
    Promise.reject()
  )
  await deleteTask(row.id)
  ElMessage.success('删除成功')
  loadPage()
}

onMounted(() => {
  loadPage()
  loadUsers()
})
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 16px;
}

.overdue {
  color: #f56c6c;
  font-weight: 600;
}

.pagination {
  margin-top: 16px;
  justify-content: flex-end;
}

.status-btn {
  margin-left: 12px;
}

.comment-item {
  padding: 8px 0;
  border-bottom: 1px dashed #ebeef5;
}

.comment-user {
  font-weight: 600;
  margin-right: 8px;
}

.comment-time {
  font-size: 12px;
  color: #9ca3af;
}

.comment-input {
  margin-top: 12px;
}

.progress-text {
  margin-left: 12px;
  color: #6b7280;
  font-size: 13px;
}

.record-text {
  color: #6b7280;
  font-size: 13px;
}
</style>
