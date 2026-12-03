import request from './request'

/** 发送对话消息：POST /api/agent/chat */
export function chat(data) {
  return request.post('/agent/chat', data)
}

/** 历史会话分页：GET /api/agent/session/page */
export function pageSessions(params) {
  return request.get('/agent/session/page', { params })
}

/** 新建会话：POST /api/agent/session/create */
export function createSession(data) {
  return request.post('/agent/session/create', data)
}

/** 重命名会话：PUT /api/agent/session/{id}/rename */
export function renameSession(id, title) {
  return request.put(`/agent/session/${id}/rename`, { title })
}

/** 删除会话：DELETE /api/agent/session/{id} */
export function deleteSession(id) {
  return request.delete(`/agent/session/${id}`)
}

/** 会话消息列表：GET /api/agent/session/{id}/messages */
export function sessionMessages(id) {
  return request.get(`/agent/session/${id}/messages`)
}

/** 提交智能任务（异步执行）：POST /api/agent/execute */
export function executeTask(data) {
  return request.post('/agent/execute', data)
}

/** 执行详情：GET /api/agent/execution/{id} */
export function executionDetail(id) {
  return request.get(`/agent/execution/${id}`)
}

/** 执行历史分页：GET /api/agent/execution/page */
export function executionPage(params) {
  return request.get('/agent/execution/page', { params })
}

/** 人工确认：POST /api/agent/confirm/{id} */
export function confirmExecution(id, data) {
  return request.post(`/agent/confirm/${id}`, data)
}

/** 取消执行：POST /api/agent/cancel/{id} */
export function cancelExecution(id) {
  return request.post(`/agent/cancel/${id}`)
}

/** SSE 事件流地址：EventSource 无法设置请求头，Token 通过查询参数传递 */
export function executionStreamUrl(executionId, token) {
  return `/api/agent/stream/${executionId}?token=${encodeURIComponent(token || '')}`
}
