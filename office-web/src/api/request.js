import axios from 'axios'
import { ElMessage } from 'element-plus'

// Token 持久化键（W1.4.1）：stores/user.js 与本文件共用，避免循环依赖
export const TOKEN_KEY = 'office_token'

const request = axios.create({
  baseURL: '/api',
  timeout: 30000
})

// 统一 401 处理：清 Token 并跳登录页（整页跳转，覆盖过滤器 401 与业务 401 两种来源）
function redirectToLogin() {
  localStorage.removeItem(TOKEN_KEY)
  if (window.location.pathname !== '/login') {
    const redirect = encodeURIComponent(window.location.pathname + window.location.search)
    window.location.href = `/login?redirect=${redirect}`
  }
}

// 请求拦截器：自动携带 Authorization
request.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// 响应拦截器：统一错误码处理（业务错误 HTTP 200 + body.code，框架错误真实 HTTP 状态）
request.interceptors.response.use(
  (response) => {
    const res = response.data
    if (res && typeof res.code === 'number') {
      if (res.code === 200) {
        return res
      }
      if (res.code === 401) {
        redirectToLogin()
        return Promise.reject(new Error(res.message || '登录已过期'))
      }
      ElMessage.error(res.message || '请求失败')
      return Promise.reject(new Error(res.message || '请求失败'))
    }
    return res
  },
  (error) => {
    const status = error.response?.status
    if (status === 401) {
      redirectToLogin()
    } else if (status === 403) {
      ElMessage.error('没有权限执行该操作')
    } else if (status >= 500) {
      ElMessage.error('服务器繁忙，请稍后再试')
    } else {
      ElMessage.error(error.response?.data?.message || error.message || '网络错误')
    }
    return Promise.reject(error)
  }
)

export default request
