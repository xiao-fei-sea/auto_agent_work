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
