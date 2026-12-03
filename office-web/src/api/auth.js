import request from './request'

/** 登录：POST /api/auth/login，成功返回 {token, expiresIn}，失败业务码 1001 */
export function login(data) {
  return request.post('/auth/login', data)
}

/** 注册：POST /api/auth/register，创建账号（默认 EMPLOYEE 角色）并自动登录，用户名重复返回 1002 */
export function register(data) {
  return request.post('/auth/register', data)
}

/** 当前用户信息：GET /api/user/info，返回用户、部门、角色、权限点 */
export function getUserInfo() {
  return request.get('/user/info')
}
