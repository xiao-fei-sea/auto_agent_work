<template>
  <div class="page-container">
    <el-card shadow="never" class="chat-card" :body-style="{ padding: '0' }">
      <div class="chat-header">
        <el-radio-group v-model="mode" size="small">
          <el-radio-button value="chat">对话</el-radio-button>
          <el-radio-button value="execute">执行任务</el-radio-button>
        </el-radio-group>
        <span v-if="mode === 'execute'" class="mode-tip">执行任务能力将在第 4～6 周接入，当前请使用对话模式</span>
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
              v-for="item in sessions"
              :key="item.id"
              class="session-item"
              :class="{ active: item.id === currentSessionId }"
              @click="selectSession(item.id)"
            >
              <div class="session-main">
                <div class="session-title">{{ item.title }}</div>
                <div class="session-meta">{{ item.messageCount }} 条 · {{ item.updateTime || item.createTime }}</div>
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
            <el-empty v-if="!sessions.length" description="暂无会话" :image-size="60" />
          </div>
        </aside>

        <section class="message-pane">
          <div ref="messageBox" class="message-list">
            <div v-if="!messages.length" class="message-empty">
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
              v-for="(item, index) in messages"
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
              :disabled="mode === 'execute'"
              placeholder="输入你的需求，Enter 发送，Shift + Enter 换行"
              @keydown.enter="onEnter"
            />
            <div class="input-actions">
              <span class="input-tip">未配置模型密钥时由离线规则引擎回复</span>
              <el-button
                type="primary"
                :loading="sending"
                :disabled="mode === 'execute' || !draft.trim()"
                @click="onSend"
              >
                发送
              </el-button>
            </div>
          </div>
        </section>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { nextTick, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  chat,
  createSession,
  deleteSession,
  pageSessions,
  renameSession,
  sessionMessages
} from '../../../api/agent'

const route = useRoute()

// 对话页与智能任务创建页复用同一组件，用路由 meta.mode 区分默认模式
const mode = ref(route.meta.mode === 'execute' ? 'execute' : 'chat')
watch(
  () => route.meta.mode,
  (value) => {
    mode.value = value === 'execute' ? 'execute' : 'chat'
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

async function loadSessions() {
  try {
    const res = await pageSessions({ pageNum: 1, pageSize: 50, keyword: keyword.value || undefined })
    sessions.value = res.data.list || []
  } catch (e) {
    // 请求拦截器已统一提示
  }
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
  if (!text || sending.value || mode.value === 'execute') {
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
  font-size: 13px;
  color: #303133;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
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
</style>
