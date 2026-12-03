<template>
  <div class="page-container">
    <el-card shadow="never" class="chat-card" :body-style="{ padding: '0' }">
      <div class="chat-header">
        <el-radio-group v-model="mode" size="small">
          <el-radio-button value="chat">对话</el-radio-button>
          <el-radio-button value="execute">执行任务</el-radio-button>
        </el-radio-group>
        <span v-if="mode === 'execute'" class="mode-tip">执行任务：AI 拆解为多个步骤，进度实时推送</span>
        <div class="header-right">
          <el-tag v-if="offline" size="small" type="warning">离线规则引擎</el-tag>
          <span class="session-no">{{ currentSessionId ? `会话 #${currentSessionId}` : '新会话' }}</span>
        </div>
      </div>

      <div class="chat-body">
        <aside class="session-pane">
          <div class="session-tools">
            <el-input
              v-model="keyword"
              placeholder="搜索会话"
              size="small"
              clearable
              @keyup.enter="loadSessions"
              @clear="loadSessions"
            />
            <el-button type="primary" size="small" class="new-btn" @click="onNewSession">新建会话</el-button>
          </div>
          <div class="session-list">
            <div
              v-for="(item, index) in sessions"
              :key="item.id"
              class="session-item"
              :class="{ active: item.id === currentSessionId }"
              @click="selectSession(item.id)"
            >
              <div class="session-main">
                <div class="session-title">
                  <span class="title-text">{{ item.title }}</span>
                  <el-tag v-if="index === 0 && !keyword" size="small" class="recent-tag">最近</el-tag>
                </div>
                <div class="session-meta">{{ item.messageCount }} 条 · {{ formatTime(item.updateTime || item.createTime) }}</div>
              </div>
              <el-dropdown trigger="click" @command="(cmd) => onSessionCommand(cmd, item)">
                <span class="session-more" @click.stop>⋮</span>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="rename">重命名</el-dropdown-item>
                    <el-dropdown-item command="delete" divided>删除</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
            <el-empty
              v-if="!sessions.length"
              :description="keyword ? '没有匹配的会话' : '暂无会话'"
              :image-size="60"
            />
          </div>
        </aside>

        <section class="message-pane">
          <div ref="messageBox" class="message-list">
            <!-- 执行模式：实时事件流（W6.2.4） -->
            <div v-if="mode === 'execute'" class="exec-panel">
              <div class="exec-head">
                <span class="exec-title">执行任务</span>
                <el-tag v-if="executionStatus" size="small" :type="statusTagType(executionStatus)">
                  {{ statusText(executionStatus) }}
                </el-tag>
                <span v-if="executionId" class="exec-no">执行 #{{ executionId }}</span>
                <el-button
                  v-if="running"
                  class="exec-cancel"
                  size="small"
                  type="danger"
                  text
                  @click="onCancelExecution"
                >
                  取消执行
                </el-button>
                <template v-if="executionStatus === 'WAITING_CONFIRM'">
                  <el-button size="small" type="primary" @click="openConfirm(true)">确认继续</el-button>
                  <el-button size="small" type="danger" plain @click="openConfirm(false)">拒绝执行</el-button>
                </template>
              </div>
              <el-timeline v-if="events.length" class="exec-timeline">
                <el-timeline-item
                  v-for="(item, index) in events"
                  :key="index"
                  :timestamp="item.time"
                  :type="timelineType(item)"
                >
                  <div class="evt-line">
                    <el-tag size="small" :type="tagType(item.status)">{{ eventTypeText(item.eventType) }}</el-tag>
                    <span class="evt-text">{{ item.text }}</span>
                  </div>
                </el-timeline-item>
              </el-timeline>
              <el-empty v-else description="输入需求后，AI 将拆解并逐步骤执行" :image-size="60" />

              <!-- 最终结果卡片（W6.3.2） -->
              <el-card v-if="result" shadow="never" class="result-card">
                <div class="result-head">
                  <span class="result-title">执行结果</span>
                  <el-tag size="small" :type="statusTagType(result.status)">{{ statusText(result.status) }}</el-tag>
                  <el-button link type="primary" class="result-link" @click="goCenter">查看执行详情</el-button>
                </div>
                <div class="result-body">
                  <div class="result-item">步骤：{{ result.successSteps }}/{{ result.totalSteps }} 成功</div>
                  <div class="result-item">失败：{{ result.failedSteps || 0 }}</div>
                  <div class="result-item">耗时：{{ formatDuration(result.duration) }}</div>
                </div>
                <div v-if="result.message" class="result-message">{{ result.message }}</div>
              </el-card>

              <!-- 人工确认（W6.3.6） -->
              <el-dialog v-model="confirmVisible" :title="confirmApproved ? '确认继续执行' : '拒绝执行'" width="460px">
                <el-alert
                  type="warning"
                  :closable="false"
                  show-icon
                  :title="confirmApproved ? '确认后敏感步骤将继续执行' : '拒绝后该步骤与执行将被取消'"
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

            <div v-if="mode !== 'execute' && !messages.length" class="message-empty">
              <h3>智能办公助手</h3>
              <p>可以让我帮你创建任务、安排日程、搜索文件或发送通知。</p>
              <div class="examples">
                <el-tag
                  v-for="item in examples"
                  :key="item"
                  class="example"
                  type="info"
                  @click="draft = item"
                >
                  {{ item }}
                </el-tag>
              </div>
            </div>

            <div
              v-for="(item, index) in mode === 'execute' ? [] : messages"
              :key="item.id || index"
              class="message-row"
              :class="item.role === 'USER' ? 'from-user' : 'from-assistant'"
            >
              <div class="avatar">{{ item.role === 'USER' ? '我' : 'AI' }}</div>
              <div class="bubble-wrap">
                <div class="bubble">{{ item.content }}</div>
                <div class="message-time">{{ item.createTime }}</div>
              </div>
            </div>

            <div v-if="sending" class="message-row from-assistant">
              <div class="avatar">AI</div>
              <div class="bubble-wrap">
                <div class="bubble loading">正在思考…</div>
              </div>
            </div>
          </div>

          <div class="input-area">
            <el-input
              v-model="draft"
              type="textarea"
              :rows="3"
              resize="none"
              maxlength="2000"
              show-word-limit
              :disabled="sending"
              :placeholder="mode === 'execute'
                ? '描述要完成的任务，例如：帮我创建任务 项目评审 负责人张三 本周五截止'
                : '输入你的需求，Enter 发送，Shift + Enter 换行'"
              @keydown.enter="onEnter"
            />
            <div class="input-actions">
              <span class="input-tip">未配置模型密钥时由离线规则引擎回复</span>
              <el-button
                type="primary"
                :loading="sending"
                :disabled="!draft.trim() || sending"
                @click="onSend"
              >
                {{ mode === 'execute' ? '执行' : '发送' }}
              </el-button>
            </div>
          </div>
        </section>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  cancelExecution,
  chat,
  confirmExecution,
  createSession,
  deleteSession,
  executeTask,
  executionDetail,
  executionStreamUrl,
  pageSessions,
  renameSession,
  sessionMessages
} from '../../../api/agent'
import { TOKEN_KEY } from '../../../api/request'

const route = useRoute()
const router = useRouter()

// 对话页与智能任务创建页复用同一组件，用路由 meta.mode 区分默认模式
const mode = ref(route.meta.mode === 'execute' ? 'execute' : 'chat')
watch(
  () => route.meta.mode,
  (value) => {
    mode.value = value === 'execute' ? 'execute' : 'chat'
    if (mode.value === 'chat') {
      closeStream()
    }
  }
)

const examples = [
  '帮我创建任务 项目评审 本周五截止',
  '查看我的任务',
  '安排一个项目评审会议 明天下午3点 地点3楼会议室',
  '查一下员工张三',
  '通知张三 明天上午10点开会'
]

const keyword = ref('')
const sessions = ref([])
const currentSessionId = ref(null)
const messages = ref([])
const draft = ref('')
const sending = ref(false)
const offline = ref(false)
const messageBox = ref()

// 执行模式状态（W6.2.4）：事件流与执行状态
const events = ref([])
const executionId = ref(null)
const executionStatus = ref('')
const running = ref(false)
// 执行结果卡片（W6.3.2）
const result = ref(null)
// 人工确认（W6.3.6）
const confirmVisible = ref(false)
const confirmApproved = ref(true)
const confirmRemark = ref('')
const confirming = ref(false)
let eventSource = null
// SSE 不可用时的降级轮询定时器（W6.3.2）
let pollTimer = null

const EVENT_TYPE_TEXT = {
  'agent-plan': '计划',
  'agent-step': '步骤',
  'agent-tool': '工具',
  'agent-confirm': '确认',
  'agent-finish': '完成'
}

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

function eventTypeText(type) {
  return EVENT_TYPE_TEXT[type] || type
}

function statusText(status) {
  return STATUS_TEXT[status] || status
}

function tagType(status) {
  if (status === 'SUCCESS') return 'success'
  if (status === 'FAILED') return 'danger'
  if (status === 'WAITING_CONFIRM' || status === 'RUNNING') return 'warning'
  if (status === 'SKIPPED' || status === 'CANCELLED') return 'info'
  return ''
}

function statusTagType(status) {
  if (status === 'SUCCESS') return 'success'
  if (status === 'FAILED') return 'danger'
  if (status === 'CANCELLED') return 'info'
  return 'warning'
}

function timelineType(item) {
  if (item.status === 'SUCCESS') return 'success'
  if (item.status === 'FAILED') return 'danger'
  if (item.status === 'WAITING_CONFIRM') return 'warning'
  return 'primary'
}

async function loadSessions() {
  try {
    const res = await pageSessions({ pageNum: 1, pageSize: 50, keyword: keyword.value || undefined })
    // 最近使用排序（W6.3.1）：服务端按更新时间倒序，前端再兜底一次，避免时间格式差异导致乱序
    sessions.value = (res.data.list || []).slice().sort((a, b) => {
      const left = timeValue(a.updateTime || a.createTime)
      const right = timeValue(b.updateTime || b.createTime)
      if (left !== right) {
        return right - left
      }
      return (b.id || 0) - (a.id || 0)
    })
  } catch (e) {
    // 请求拦截器已统一提示
  }
}

function timeValue(text) {
  if (!text) {
    return 0
  }
  const value = new Date(String(text).replace(' ', 'T')).getTime()
  return Number.isNaN(value) ? 0 : value
}

function formatTime(text) {
  if (!text) {
    return '-'
  }
  return String(text).replace('T', ' ').slice(0, 16)
}

async function selectSession(id) {
  if (sending.value || id === currentSessionId.value) {
    return
  }
  currentSessionId.value = id
  messages.value = []
  try {
    const res = await sessionMessages(id)
    messages.value = res.data || []
    await scrollToBottom()
  } catch (e) {
    currentSessionId.value = null
  }
}

async function onNewSession() {
  try {
    const res = await createSession({})
    currentSessionId.value = res.data.id
    messages.value = []
    draft.value = ''
    offline.value = false
    await loadSessions()
  } catch (e) {
    // 请求拦截器已统一提示
  }
}

async function onSessionCommand(command, item) {
  if (command === 'rename') {
    try {
      const { value } = await ElMessageBox.prompt('请输入新的会话标题', '重命名会话', {
        inputValue: item.title,
        inputValidator: (text) => (text && text.trim() ? true : '标题不能为空')
      })
      await renameSession(item.id, value.trim())
      await loadSessions()
      ElMessage.success('已重命名')
    } catch (e) {
      // 取消或请求失败
    }
    return
  }
  try {
    await ElMessageBox.confirm(`确定删除会话「${item.title}」吗？`, '删除会话', { type: 'warning' })
    await deleteSession(item.id)
    if (currentSessionId.value === item.id) {
      currentSessionId.value = null
      messages.value = []
    }
    await loadSessions()
    ElMessage.success('已删除')
  } catch (e) {
    // 取消或请求失败
  }
}

function onEnter(event) {
  if (event.shiftKey || event.isComposing) {
    return
  }
  event.preventDefault()
  onSend()
}

async function onSend() {
  const text = draft.value.trim()
  if (!text || sending.value) {
    return
  }
  if (mode.value === 'execute') {
    await startExecute(text)
    return
  }
  messages.value.push({ role: 'USER', content: text, createTime: nowText() })
  draft.value = ''
  sending.value = true
  await scrollToBottom()
  try {
    const res = await chat({ message: text, sessionId: currentSessionId.value })
    currentSessionId.value = res.data.sessionId
    offline.value = res.data.offline
    messages.value.push({
      id: res.data.messageId,
      role: 'ASSISTANT',
      content: res.data.reply,
      createTime: nowText()
    })
    await loadSessions()
  } catch (e) {
    // 请求拦截器已统一提示，保留用户消息便于重试
  } finally {
    sending.value = false
    await scrollToBottom()
  }
}

async function scrollToBottom() {
  await nextTick()
  if (messageBox.value) {
    messageBox.value.scrollTop = messageBox.value.scrollHeight
  }
}

// ---------------- 执行模式：提交 + SSE 实时事件（W6.2.4） ----------------

async function startExecute(text) {
  closeStream()
  events.value = []
  result.value = null
  executionStatus.value = 'PENDING'
  executionId.value = null
  running.value = true
  sending.value = true
  draft.value = ''
  try {
    const res = await executeTask({ userRequest: text, sessionId: currentSessionId.value })
    executionId.value = res.data.executionId
    events.value.push({
      eventType: 'agent-submit',
      status: res.data.status || 'PENDING',
      text: `任务已提交，执行编号 ${res.data.executionNo}`,
      time: nowText()
    })
    await scrollToBottom()
    openStream()
  } catch (e) {
    running.value = false
  } finally {
    sending.value = false
  }
}

function openStream() {
  const token = localStorage.getItem(TOKEN_KEY)
  eventSource = new EventSource(executionStreamUrl(executionId.value, token))
  let received = false
  Object.keys(EVENT_TYPE_TEXT).forEach((type) => {
    eventSource.addEventListener(type, (evt) => {
      received = true
      handleEvent(type, evt.data)
    })
  })
  eventSource.onerror = () => {
    closeStream()
    // 服务端在结束事件后主动关闭连接属正常情况；仍在执行说明 SSE 不可用，降级轮询
    if (!running.value) {
      return
    }
    events.value.push({
      eventType: 'agent-tool',
      status: 'RUNNING',
      text: received ? '事件流已断开，切换为轮询获取执行状态' : '事件流不可用，切换为轮询获取执行状态',
      time: nowText()
    })
    startPolling()
  }
}

// SSE 不可用时的降级轮询（W6.3.2）：每 2 秒拉取执行详情，结束后补一条完成事件
function startPolling() {
  stopPolling()
  pollTimer = setInterval(async () => {
    if (!executionId.value) {
      stopPolling()
      return
    }
    try {
      const res = await executionDetail(executionId.value)
      const data = res.data
      executionStatus.value = data.status
      if (data.status === 'WAITING_CONFIRM') {
        running.value = false
        stopPolling()
        events.value.push({
          eventType: 'agent-confirm',
          status: 'WAITING_CONFIRM',
          text: '存在敏感操作，等待人工确认',
          time: nowText()
        })
        return
      }
      if (isFinalStatus(data.status)) {
        running.value = false
        stopPolling()
        result.value = {
          status: data.status,
          totalSteps: data.totalSteps,
          successSteps: data.successSteps,
          failedSteps: data.failedSteps,
          duration: durationOf(data),
          message: data.message
        }
        events.value.push({
          eventType: 'agent-finish',
          status: data.status,
          text: `执行结束：${statusText(data.status)}（步骤 ${data.successSteps || 0}/${data.totalSteps || 0} 成功）`,
          time: nowText()
        })
        scrollToBottom()
      }
    } catch (e) {
      stopPolling()
    }
  }, 2000)
}

function stopPolling() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

function isFinalStatus(status) {
  return ['SUCCESS', 'FAILED', 'CANCELLED'].includes(status)
}

function durationOf(detail) {
  if (!detail.startTime || !detail.endTime) {
    return 0
  }
  const start = new Date(String(detail.startTime).replace(' ', 'T')).getTime()
  const end = new Date(String(detail.endTime).replace(' ', 'T')).getTime()
  return Math.max(0, end - start)
}

function handleEvent(type, raw) {
  let data
  try {
    data = JSON.parse(raw)
  } catch (e) {
    return
  }
  const text = buildEventText(type, data)
  events.value.push({ eventType: type, status: data.status, text, time: nowText() })
  scrollToBottom()
  if (type === 'agent-finish') {
    const extras = data.extras || {}
    executionStatus.value = data.status
    result.value = {
      status: data.status,
      totalSteps: extras.totalSteps,
      successSteps: extras.successSteps,
      failedSteps: extras.failedSteps,
      duration: extras.duration,
      message: extras.finalResult || data.message
    }
    running.value = false
    closeStream()
  } else if (data.status === 'WAITING_CONFIRM') {
    // 挂起等待确认时保持连接，确认后事件继续推送
    executionStatus.value = 'WAITING_CONFIRM'
    running.value = false
  } else if (data.status) {
    executionStatus.value = 'RUNNING'
  }
}

function buildEventText(type, data) {
  if (type === 'agent-plan') {
    return `${data.message}（目标：${data.extras?.goal || '-'}）`
  }
  if (type === 'agent-tool') {
    return `${data.agentType || ''} 调用工具 ${data.extras?.toolName || ''}，状态 ${data.status}，耗时 ${data.extras?.duration || 0}ms`
  }
  if (type === 'agent-finish') {
    const extras = data.extras || {}
    return `${data.message}（步骤 ${extras.successSteps}/${extras.totalSteps} 成功，耗时 ${extras.duration || 0}ms）`
  }
  return `${data.agentType || ''} ${data.stepId || ''} ${data.status || ''}：${data.message || ''}`
}

async function onCancelExecution() {
  if (!executionId.value) {
    return
  }
  try {
    await cancelExecution(executionId.value)
    executionStatus.value = 'CANCELLED'
    running.value = false
    events.value.push({ eventType: 'agent-finish', status: 'CANCELLED', text: '已取消执行', time: nowText() })
    result.value = { status: 'CANCELLED', totalSteps: 0, successSteps: 0, failedSteps: 0, duration: 0, message: '执行已取消' }
    closeStream()
    ElMessage.success('已取消执行')
  } catch (e) {
    // 请求拦截器已提示
  }
}

function goCenter() {
  if (executionId.value) {
    router.push(`/ai/center/${executionId.value}`)
  }
}

// ---------------- 人工确认（W6.3.6） ----------------

function openConfirm(approved) {
  confirmApproved.value = approved
  confirmRemark.value = ''
  confirmVisible.value = true
}

async function submitConfirm() {
  if (!executionId.value) {
    return
  }
  confirming.value = true
  try {
    await confirmExecution(executionId.value, {
      confirmed: confirmApproved.value,
      remark: confirmRemark.value || undefined
    })
    confirmVisible.value = false
    executionStatus.value = 'RUNNING'
    running.value = true
    events.value.push({
      eventType: 'agent-confirm',
      status: confirmApproved.value ? 'CONFIRMED' : 'REJECTED',
      text: confirmApproved.value ? '已确认，继续执行' : '已拒绝，执行取消',
      time: nowText()
    })
    ElMessage.success(confirmApproved.value ? '已确认，继续执行' : '已拒绝执行')
    if (!eventSource && confirmApproved.value) {
      openStream()
    }
  } catch (e) {
    // 请求拦截器已提示
  } finally {
    confirming.value = false
  }
}

function formatDuration(ms) {
  const value = Number(ms) || 0
  if (value >= 1000) {
    return `${(value / 1000).toFixed(1)}s`
  }
  return `${value}ms`
}

function closeStream() {
  stopPolling()
  if (eventSource) {
    eventSource.close()
    eventSource = null
  }
}

onBeforeUnmount(closeStream)

function nowText() {
  return new Date().toLocaleTimeString('zh-CN', { hour12: false })
}

onMounted(async () => {
  await loadSessions()
  if (sessions.value.length) {
    await selectSession(sessions.value[0].id)
  }
})
</script>

<style scoped>
.page-container {
  padding: 16px;
  height: 100%;
  box-sizing: border-box;
}

.chat-card {
  height: calc(100vh - 104px);
}

.chat-header {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  border-bottom: 1px solid #ebeef5;
}

.mode-tip {
  font-size: 12px;
  color: #e6a23c;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}

.session-no {
  font-size: 12px;
  color: #909399;
}

.chat-body {
  display: flex;
  height: calc(100% - 53px);
}

.session-pane {
  width: 250px;
  border-right: 1px solid #ebeef5;
  display: flex;
  flex-direction: column;
}

.session-tools {
  display: flex;
  gap: 8px;
  padding: 12px;
  border-bottom: 1px solid #f2f3f5;
}

.new-btn {
  flex-shrink: 0;
}

.session-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}

.session-item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  border-radius: 6px;
  cursor: pointer;
}

.session-item:hover {
  background: #f5f7fa;
}

.session-item.active {
  background: #ecf5ff;
}

.session-main {
  flex: 1;
  min-width: 0;
}

.session-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #303133;
  white-space: nowrap;
  overflow: hidden;
}

.title-text {
  overflow: hidden;
  text-overflow: ellipsis;
}

.recent-tag {
  flex-shrink: 0;
  transform: scale(0.85);
  transform-origin: left center;
}

.session-meta {
  margin-top: 2px;
  font-size: 11px;
  color: #909399;
}

.session-more {
  padding: 0 4px;
  color: #909399;
}

.message-pane {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.message-list {
  flex: 1;
  overflow-y: auto;
  padding: 16px 20px;
  background: #fafafa;
}

.message-empty {
  max-width: 520px;
  margin: 60px auto 0;
  text-align: center;
  color: #606266;
}

.message-empty h3 {
  margin: 0 0 8px;
  color: #303133;
}

.message-empty p {
  margin: 0 0 16px;
  font-size: 13px;
}

.examples {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: center;
}

.example {
  cursor: pointer;
}

.message-row {
  display: flex;
  gap: 10px;
  margin-bottom: 18px;
}

.message-row.from-user {
  flex-direction: row-reverse;
}

.avatar {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: 50%;
  background: #409eff;
  color: #fff;
  font-size: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.from-assistant .avatar {
  background: #67c23a;
}

.bubble-wrap {
  max-width: 70%;
}

.bubble {
  padding: 10px 14px;
  border-radius: 8px;
  background: #fff;
  border: 1px solid #ebeef5;
  font-size: 14px;
  line-height: 1.7;
  color: #303133;
  white-space: pre-wrap;
  word-break: break-word;
}

.from-user .bubble {
  background: #409eff;
  border-color: #409eff;
  color: #fff;
}

.bubble.loading {
  color: #909399;
}

.message-time {
  margin-top: 4px;
  font-size: 11px;
  color: #c0c4cc;
}

.from-user .message-time {
  text-align: right;
}

.input-area {
  border-top: 1px solid #ebeef5;
  padding: 12px 16px;
}

.input-actions {
  margin-top: 8px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.input-tip {
  font-size: 12px;
  color: #909399;
}

.exec-panel {
  max-width: 760px;
  margin: 0 auto;
}

.exec-head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding-bottom: 8px;
  border-bottom: 1px dashed #e4e7ed;
}

.exec-title {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
}

.exec-no {
  font-size: 12px;
  color: #909399;
}

.exec-cancel {
  margin-left: auto;
}

.exec-timeline {
  margin-top: 12px;
  padding-left: 4px;
}

.evt-line {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.evt-text {
  font-size: 13px;
  color: #606266;
  line-height: 1.6;
  word-break: break-word;
}

.result-card {
  margin-top: 16px;
  background: #f7fbff;
  border-color: #c6e2ff;
}

.result-head {
  display: flex;
  align-items: center;
  gap: 8px;
}

.result-title {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
}

.result-link {
  margin-left: auto;
}

.result-body {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-top: 10px;
}

.result-item {
  font-size: 13px;
  color: #606266;
}

.result-message {
  margin-top: 8px;
  font-size: 13px;
  color: #303133;
  white-space: pre-wrap;
  word-break: break-word;
}

.confirm-alert {
  margin-bottom: 12px;
}
</style>
