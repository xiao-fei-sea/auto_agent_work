import request from './request'

/** 提交审批申请：POST /api/approval/submit */
export function submitApproval(data) {
  return request.post('/approval/submit', data)
}

/** 我的申请分页：GET /api/approval/my */
export function myApprovals(params) {
  return request.get('/approval/my', { params })
}

/** 待我审批分页：GET /api/approval/todo */
export function todoApprovals(params) {
  return request.get('/approval/todo', { params })
}

/** 我已处理的审批分页：GET /api/approval/done */
export function doneApprovals(params) {
  return request.get('/approval/done', { params })
}

/** 审批详情：GET /api/approval/{id} */
export function approvalDetail(id) {
  return request.get(`/approval/${id}`)
}

/** 审批通过：POST /api/approval/{id}/approve */
export function approveApproval(id, data) {
  return request.post(`/approval/${id}/approve`, data)
}

/** 审批驳回：POST /api/approval/{id}/reject */
export function rejectApproval(id, data) {
  return request.post(`/approval/${id}/reject`, data)
}
