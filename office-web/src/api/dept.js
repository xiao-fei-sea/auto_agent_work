import request from './request'

/** 部门树：GET /api/dept/tree，支持 deptName / status 过滤 */
export function getDeptTree(params) {
  return request.get('/dept/tree', { params })
}

export function createDept(data) {
  return request.post('/dept/create', data)
}

export function updateDept(data) {
  return request.put('/dept/update', data)
}

export function deleteDept(id) {
  return request.delete('/dept/delete', { params: { id } })
}
