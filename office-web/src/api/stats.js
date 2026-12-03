import request from './request'

/** 工作台统计：GET /api/admin/statistics */
export function getDashboardStats() {
  return request.get('/admin/statistics')
}

/** 部门成员任务量：GET /api/admin/statistics/workload */
export function getWorkload() {
  return request.get('/admin/statistics/workload')
}
