import request from './request'

/** 操作日志分页：GET /api/admin/log/page（W7.1.4） */
export function pageLogs(params) {
  return request.get('/admin/log/page', { params })
}
