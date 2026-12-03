import request from './request'

/** 工作台统计：GET /api/admin/statistics */
export function getDashboardStats() {
  return request.get('/admin/statistics')
}

/** 部门成员任务量：GET /api/admin/statistics/workload */
export function getWorkload() {
  return request.get('/admin/statistics/workload')
}

/** 统计总览：GET /api/admin/statistics/overview（W7.1.2） */
export function getOverviewStats() {
  return request.get('/admin/statistics/overview')
}

/** 任务统计：GET /api/admin/statistics/task（W7.1.2） */
export function getTaskStats() {
  return request.get('/admin/statistics/task')
}

/** Agent 统计：GET /api/admin/statistics/agent（W7.1.2） */
export function getAgentStats() {
  return request.get('/admin/statistics/agent')
}

/** 趋势统计：GET /api/admin/statistics/trend?days=N（W7.1.2） */
export function getTrendStats(days = 7) {
  return request.get('/admin/statistics/trend', { params: { days } })
}
