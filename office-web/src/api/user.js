import request from './request'

/** 用户分页：GET /api/user/page */
export function pageUsers(params) {
  return request.get('/user/page', { params })
}

export function createUser(data) {
  return request.post('/user/create', data)
}

export function updateUser(data) {
  return request.put('/user/update', data)
}

export function deleteUser(id) {
  return request.delete('/user/delete', { params: { id } })
}
