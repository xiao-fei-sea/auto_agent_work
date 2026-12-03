import axios from 'axios'

// Axios 统一封装：自动携带 Token、统一错误码处理、401 跳转在 W1.4.1（第 5 天）补充
const request = axios.create({
  baseURL: '/api',
  timeout: 30000
})

request.interceptors.response.use(
  (response) => response.data,
  (error) => Promise.reject(error)
)

export default request
