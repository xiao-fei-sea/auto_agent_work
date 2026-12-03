import request from './request'

/** 任务分页：GET /api/task/page */
export function pageTasks(params) {
  return request.get('/task/page', { params })
}

/** 任务详情（含操作记录与评论）：GET /api/task/{id} */
export function getTask(id) {
  return request.get(`/task/${id}`)
}

export function createTask(data) {
  return request.post('/task/create', data)
}

export function updateTask(data) {
  return request.put('/task/update', data)
}

/** 分配任务：POST /api/task/assign */
export function assignTask(taskId, assigneeId) {
  return request.post('/task/assign', { taskId, assigneeId })
}

/** 状态/进度更新：PUT /api/task/{id}/status */
export function updateTaskStatus(id, data) {
  return request.put(`/task/${id}/status`, data)
}

export function deleteTask(id) {
  return request.delete('/task/delete', { params: { id } })
}

/** 添加评论：POST /api/task/{id}/comment */
export function commentTask(id, content) {
  return request.post(`/task/${id}/comment`, { content })
}
