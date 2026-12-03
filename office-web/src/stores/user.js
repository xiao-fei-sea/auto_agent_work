import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import { getUserInfo, login as loginApi, register as registerApi } from '../api/auth'
import { TOKEN_KEY } from '../api/request'

/**
 * 用户状态（W1.4.2）：登录、用户信息、权限点、Token 持久化。
 */
export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem(TOKEN_KEY) || '')
  const userInfo = ref(null)

  const permissions = computed(() => userInfo.value?.permissions || [])
  const roles = computed(() => userInfo.value?.roles || [])
  const displayName = computed(() => userInfo.value?.realName || userInfo.value?.username || '')

  /** 权限点判定：菜单渲染与页面级鉴权共用 */
  function hasPermission(code) {
    return permissions.value.includes(code)
  }

  /** 登录成功后持久化 Token 并拉取用户信息 */
  async function login(username, password) {
    const res = await loginApi({ username, password })
    token.value = res.data.token
    localStorage.setItem(TOKEN_KEY, token.value)
    await fetchUserInfo()
  }

  /** 注册成功即自动登录：持久化 Token 并拉取用户信息 */
  async function register(payload) {
    const res = await registerApi(payload)
    token.value = res.data.token
    localStorage.setItem(TOKEN_KEY, token.value)
    await fetchUserInfo()
  }

  async function fetchUserInfo() {
    const res = await getUserInfo()
    userInfo.value = res.data
  }

  /** 退出登录：清空状态与持久化 Token */
  function logout() {
    token.value = ''
    userInfo.value = null
    localStorage.removeItem(TOKEN_KEY)
  }

  return { token, userInfo, permissions, roles, displayName, hasPermission, login, register, fetchUserInfo, logout }
})
