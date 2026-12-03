import { defineStore } from 'pinia'
import { ref } from 'vue'

// 用户状态：登录、登出、Token 持久化在 W1.4（第 5 天）实现
export const useUserStore = defineStore('user', () => {
  const token = ref('')
  const userInfo = ref(null)

  function logout() {
    token.value = ''
    userInfo.value = null
  }

  return { token, userInfo, logout }
})
