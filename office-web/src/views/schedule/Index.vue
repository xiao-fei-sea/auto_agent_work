<template>
  <div class="page-container">
    <el-card shadow="never">
      <div class="toolbar">
        <el-radio-group v-model="viewType" @change="reload">
          <el-radio-button value="month">月</el-radio-button>
          <el-radio-button value="week">周</el-radio-button>
          <el-radio-button value="day">日</el-radio-button>
        </el-radio-group>
        <el-date-picker
          v-model="anchor"
          :type="viewType === 'month' ? 'month' : 'date'"
          value-format="YYYY-MM-DD"
          :clearable="false"
          style="width: 160px"
          @change="reload"
        />
        <el-button type="success" @click="openCreate">新建日程</el-button>
        <span class="hint">范围：{{ rangeStart }} ~ {{ rangeEnd }}</span>
      </div>

      <el-calendar v-if="viewType === 'month'" v-model="calendarDate">
        <template #date-cell="{ data }">
          <div class="cell" @click="onCellClick(data.day)">
            <div class="cell-day">{{ data.day.split('-')[2] }}</div>
            <div
              v-for="event in eventsOfDay(data.day)"
              :key="event.id"
              class="event"
              :class="{ meeting: event.scheduleType === 1 }"
              @click.stop="openDetail(event)"
            >
              {{ event.startTime ? event.startTime.slice(11, 16) : '' }} {{ event.title }}
            </div>
          </div>
        </template>
      </el-calendar>

      <div v-else>
        <el-empty v-if="!rangeEvents.length" description="该时间段暂无日程" />
        <el-timeline v-else>
          <el-timeline-item
            v-for="event in rangeEvents"
            :key="event.id"
            :timestamp="`${event.startTime} ~ ${event.endTime.slice(11, 16)}`"
            placement="top"
          >
            <div class="event-line" @click="openDetail(event)">
              <el-tag :type="event.scheduleType === 1 ? 'warning' : 'info'" size="small">
                {{ event.scheduleType === 1 ? '会议' : '普通' }}
              </el-tag>
              <strong>{{ event.title }}</strong>
              <span class="meta">{{ event.location || '-' }} · {{ event.memberCount }} 人参与</span>
            </div>
          </el-timeline-item>
        </el-timeline>
      </div>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑日程' : '新建日程'" width="560px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" maxlength="200" />
        </el-form-item>
        <el-form-item label="内容">
          <el-input v-model="form.content" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="开始时间" prop="startTime">
          <el-date-picker
            v-model="form.startTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="结束时间" prop="endTime">
          <el-date-picker
            v-model="form.endTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="地点">
          <el-input v-model="form.location" maxlength="255" />
        </el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="form.scheduleType">
            <el-radio :value="0">普通</el-radio>
            <el-radio :value="1">会议</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="参与人">
          <el-select v-model="form.memberIds" multiple filterable style="width: 100%">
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
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" title="日程详情" width="480px">
      <template v-if="detail">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="标题">{{ detail.title }}</el-descriptions-item>
          <el-descriptions-item label="时间">{{ detail.startTime }} ~ {{ detail.endTime }}</el-descriptions-item>
          <el-descriptions-item label="地点">{{ detail.location || '-' }}</el-descriptions-item>
          <el-descriptions-item label="创建人">{{ detail.creatorName }}</el-descriptions-item>
          <el-descriptions-item label="内容">{{ detail.content || '-' }}</el-descriptions-item>
          <el-descriptions-item label="参与人">
            <el-tag v-for="member in detail.members" :key="member.userId" size="small" class="member-tag">
              {{ member.userName }}（{{ attendanceText(member.attendanceStatus) }}）
            </el-tag>
          </el-descriptions-item>
        </el-descriptions>
        <div class="attendance">
          <span>我的参与状态：</span>
          <el-radio-group v-model="myStatus" @change="onAttendance">
            <el-radio-button :value="1">参加</el-radio-button>
            <el-radio-button :value="2">不参加</el-radio-button>
          </el-radio-group>
        </div>
      </template>
      <template #footer>
        <el-button v-if="detail && detail.creatorId === userStore.userInfo?.userId" @click="onEdit">
          编辑
        </el-button>
        <el-button
          v-if="detail && detail.creatorId === userStore.userInfo?.userId"
          type="danger"
          plain
          @click="onDelete"
        >
          删除
        </el-button>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  createSchedule,
  deleteSchedule,
  getCalendar,
  getSchedule,
  updateAttendance,
  updateSchedule
} from '../../api/schedule'
import { pageUsers } from '../../api/user'
import { useUserStore } from '../../stores/user'

const userStore = useUserStore()

const viewType = ref('month')
const anchor = ref(new Date().toISOString().slice(0, 10))
const calendarDate = ref(new Date())
const events = ref([])
const saving = ref(false)
const userOptions = ref([])

const rangeStart = computed(() => {
  const base = new Date(anchor.value)
  if (viewType.value === 'month') {
    return formatDate(new Date(base.getFullYear(), base.getMonth(), 1))
  }
  if (viewType.value === 'week') {
    const day = base.getDay() === 0 ? 7 : base.getDay()
    return formatDate(new Date(base.getFullYear(), base.getMonth(), base.getDate() - day + 1))
  }
  return anchor.value
})

const rangeEnd = computed(() => {
  const base = new Date(anchor.value)
  if (viewType.value === 'month') {
    return formatDate(new Date(base.getFullYear(), base.getMonth() + 1, 0))
  }
  if (viewType.value === 'week') {
    const day = base.getDay() === 0 ? 7 : base.getDay()
    return formatDate(new Date(base.getFullYear(), base.getMonth(), base.getDate() + (7 - day)))
  }
  return anchor.value
})

const rangeEvents = computed(() => events.value)

function formatDate(date) {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

function eventsOfDay(day) {
  return events.value.filter((event) => event.startTime && event.startTime.slice(0, 10) === day)
}

async function reload() {
  const res = await getCalendar({
    viewType: viewType.value,
    startDate: rangeStart.value,
    endDate: rangeEnd.value
  })
  events.value = res.data
}

const dialogVisible = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  title: '',
  content: '',
  startTime: null,
  endTime: null,
  location: '',
  scheduleType: 0,
  memberIds: []
})

const rules = {
  title: [{ required: true, message: '请输入日程标题', trigger: 'blur' }],
  startTime: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  endTime: [{ required: true, message: '请选择结束时间', trigger: 'change' }]
}

function openCreate() {
  Object.assign(form, {
    id: null,
    title: '',
    content: '',
    startTime: `${anchor.value} 09:00:00`,
    endTime: `${anchor.value} 10:00:00`,
    location: '',
    scheduleType: 0,
    memberIds: []
  })
  dialogVisible.value = true
}

function onCellClick(day) {
  anchor.value = day
  openCreate()
}

async function onSubmit() {
  await formRef.value.validate().catch(() => Promise.reject())
  saving.value = true
  try {
    const payload = {
      id: form.id,
      title: form.title,
      content: form.content || undefined,
      startTime: form.startTime,
      endTime: form.endTime,
      location: form.location || undefined,
      scheduleType: form.scheduleType,
      memberIds: form.memberIds
    }
    if (form.id) {
      await updateSchedule(payload)
    } else {
      await createSchedule(payload)
    }
    ElMessage.success(form.id ? '修改成功' : '创建成功')
    dialogVisible.value = false
    reload()
  } finally {
    saving.value = false
  }
}

const detailVisible = ref(false)
const detail = ref(null)
const myStatus = ref(null)

async function openDetail(event) {
  const res = await getSchedule(event.id)
  detail.value = res.data
  myStatus.value = res.data.myAttendanceStatus
  detailVisible.value = true
}

function onEdit() {
  const current = detail.value
  Object.assign(form, {
    id: current.id,
    title: current.title,
    content: current.content || '',
    startTime: current.startTime,
    endTime: current.endTime,
    location: current.location || '',
    scheduleType: current.scheduleType,
    memberIds: (current.members || []).map((member) => member.userId)
  })
  detailVisible.value = false
  dialogVisible.value = true
}

async function onAttendance(status) {
  await updateAttendance(detail.value.id, status)
  ElMessage.success('参与状态已更新')
  const res = await getSchedule(detail.value.id)
  detail.value = res.data
}

async function onDelete() {
  await ElMessageBox.confirm('确定删除该日程吗？', '提示', { type: 'warning' }).catch(() => Promise.reject())
  await deleteSchedule(detail.value.id)
  ElMessage.success('删除成功')
  detailVisible.value = false
  reload()
}

function attendanceText(status) {
  return { 0: '未响应', 1: '参加', 2: '不参加' }[status] ?? '未响应'
}

onMounted(async () => {
  await reload()
  try {
    const res = await pageUsers({ pageNum: 1, pageSize: 100 })
    userOptions.value = res.data.list
  } catch (e) {
    userOptions.value = []
  }
})
</script>

<style scoped>
.page-container {
  padding: 16px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

.hint {
  color: #9ca3af;
  font-size: 13px;
}

.cell {
  height: 100%;
}

.cell-day {
  font-size: 13px;
  color: #6b7280;
}

.event {
  margin-top: 2px;
  padding: 0 4px;
  font-size: 12px;
  line-height: 18px;
  color: #fff;
  background: #409eff;
  border-radius: 3px;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.event.meeting {
  background: #e6a23c;
}

.event-line {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
}

.meta {
  color: #9ca3af;
  font-size: 13px;
}

.member-tag {
  margin-right: 6px;
}

.attendance {
  margin-top: 16px;
  display: flex;
  align-items: center;
  gap: 12px;
}
</style>
