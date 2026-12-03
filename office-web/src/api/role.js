import request from './request'

/** 角色分页：GET /api/role/page */
export function pageRoles(params) {
  return request.get('/role/page', { params })
}

export function createRole(data) {
  return request.post('/role/create', data)
}

export function updateRole(data) {
  return request.put('/role/update', data)
}

export function deleteRole(roleId) {
  return request.delete('/role/delete', { params: { roleId } })
}

/** 全量权限点树：GET /api/role/permission-tree */
export function getPermissionTree() {
  return request.get('/role/permission-tree')
}

/** 角色已授权权限点 ID：GET /api/role/{roleId}/menus */
export function getRolePermissionIds(roleId) {
  return request.get(`/role/${roleId}/menus`)
}

/** 分配权限点：PUT /api/role/{roleId}/menus（全量覆盖） */
export function assignRolePermissions(roleId, permissionIds) {
  return request.put(`/role/${roleId}/menus`, permissionIds)
}
