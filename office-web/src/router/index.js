import { createRouter, createWebHistory } from 'vue-router'

import { flattenMenu } from './menu'
import { useUserStore } from '../stores/user'

const login = () => import('../views/login/Index.vue')
const register = () => import('../views/register/Index.vue')
const layout = () => import('../layout/MainLayout.vue')
const dashboard = () => import('../views/home/Index.vue')
const placeholder = () => import('../views/placeholder/Index.vue')

// 已实现的业务页面（W2.1 系统管理、W2.2 任务、W2.3 日程、W2.4 文件、W2.5 工作台/工作量）
const systemUser = () => import('../views/system/user/Index.vue')
const systemDept = () => import('../views/system/dept/Index.vue')
const systemRole = () => import('../views/system/role/Index.vue')
const taskPage = () => import('../views/task/Index.vue')
const schedulePage = () => import('../views/schedule/Index.vue')
const filePage = () => import('../views/file/Index.vue')
const workloadPage = () => import('../views/team/workload/Index.vue')
// W3.2.5 AI 对话页：对话与智能任务创建复用同一组件
const agentChatPage = () => import('../views/ai/chat/Index.vue')
// W6.1.4 审批三页复用同一组件，通过 meta.approvalTab 区分初始页签
const approvalPage = () => import('../views/approval/Index.vue')
const workflowPage = () => import('../views/system/workflow/Index.vue')
// W6.3.3 Agent 执行中心列表
const agentCenterPage = () => import('../views/ai/center/Index.vue')
// W6.3.4 执行详情监控面板
const agentCenterDetailPage = () => import('../views/ai/center/Detail.vue')
// W6.3.5 执行历史
const agentHistoryPage = () => import('../views/ai/history/Index.vue')
// W7.1.2 数据分析页
const statsPage = () => import('../views/system/stats/Index.vue')
// W7.1.4 操作日志查询页
const logPage = () => import('../views/system/log/Index.vue')

const implementedPages = {
  '/system/user': systemUser,
  '/system/dept': systemDept,
  '/system/role': systemRole,
  '/task': taskPage,
  '/team/task': taskPage,
  '/schedule': schedulePage,
  '/team/calendar': schedulePage,
  '/file': filePage,
  '/team/workload': workloadPage,
  '/ai/chat': agentChatPage,
  '/ai/create': agentChatPage,
  '/ai/center': agentCenterPage,
  '/ai/history': agentHistoryPage,
  '/approval/mine': approvalPage,
  '/approval/todo': approvalPage,
  '/approval/record': approvalPage,
  '/system/workflow': workflowPage,
  '/system/stats': statsPage,
  '/system/log': logPage
}

// 由菜单树自动生成业务占位路由（W1.4.3），已实现的页面不再生成占位
const businessRoutes = flattenMenu()
  .filter((item) => item.path !== '/dashboard' && !implementedPages[item.path])
  .map((item) => ({
    path: item.path,
    component: placeholder,
    meta: { title: item.title, permission: item.permission }
  }))

const implementedRoutes = [
  {
    path: '/system/user',
    component: systemUser,
    meta: { title: '用户管理', permission: 'user:list' }
  },
  {
    path: '/system/dept',
    component: systemDept,
    meta: { title: '部门管理', permission: 'dept:list' }
  },
  {
    path: '/system/role',
    component: systemRole,
    meta: { title: '角色权限', permission: 'role:list' }
  },
  {
    path: '/task',
    component: taskPage,
    meta: { title: '我的任务', permission: 'task:list' }
  },
  {
    path: '/team/task',
    component: taskPage,
    meta: { title: '部门任务', permission: 'task:list' }
  },
  {
    path: '/schedule',
    component: schedulePage,
    meta: { title: '日程管理', permission: 'schedule:list' }
  },
  {
    path: '/team/calendar',
    component: schedulePage,
    meta: { title: '团队日历', permission: 'schedule:list' }
  },
  {
    path: '/file',
    component: filePage,
    meta: { title: '文件管理', permission: 'file:list' }
  },
  {
    path: '/team/workload',
    component: workloadPage,
    meta: { title: '团队工作量', permission: 'stats:view' }
  },
  {
    path: '/ai/chat',
    component: agentChatPage,
    meta: { title: 'AI 对话', permission: 'agent:execute', mode: 'chat' }
  },
  {
    path: '/ai/create',
    component: agentChatPage,
    meta: { title: '智能任务创建', permission: 'task:create', mode: 'execute' }
  },
  {
    path: '/approval/mine',
    component: approvalPage,
    meta: { title: '我的申请', permission: 'approval:submit', approvalTab: 'mine' }
  },
  {
    path: '/approval/todo',
    component: approvalPage,
    meta: { title: '待我审批', permission: 'approval:todo', approvalTab: 'todo' }
  },
  {
    path: '/approval/record',
    component: approvalPage,
    meta: { title: '审批记录', permission: 'approval:list', approvalTab: 'record' }
  },
  {
    path: '/ai/center',
    component: agentCenterPage,
    meta: { title: 'Agent 执行中心', permission: 'agent:execute' }
  },
  {
    path: '/ai/center/:id',
    component: agentCenterDetailPage,
    meta: { title: '执行详情', permission: 'agent:execute' }
  },
  {
    path: '/ai/history',
    component: agentHistoryPage,
    meta: { title: '执行历史', permission: 'agent:execute' }
  },
  {
    path: '/system/workflow',
    component: workflowPage,
    meta: { title: '工作流配置', permission: 'config:list' }
  },
  {
    path: '/system/stats',
    component: statsPage,
    meta: { title: '数据统计', permission: 'stats:view' }
  },
  {
    path: '/system/log',
    component: logPage,
    meta: { title: '操作日志', permission: 'log:list' }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: login, meta: { public: true, title: '登录' } },
    { path: '/register', name: 'register', component: register, meta: { public: true, title: '注册' } },
    {
      path: '/',
      component: layout,
      redirect: '/dashboard',
      children: [
        { path: 'dashboard', name: 'dashboard', component: dashboard, meta: { title: '工作台' } },
        ...implementedRoutes,
        ...businessRoutes
      ]
    },
    { path: '/:pathMatch(.*)*', redirect: '/' }
  ]
})

/**
 * 路由守卫（W1.4.3）：
 * 1. 白名单（登录页）外未登录一律重定向 /login 并带回跳地址；
 * 2. 已登录访问登录页回首页；
 * 3. 首次进入拉取用户信息（刷新恢复会话）；
 * 4. 按权限点拦截无权访问的路由。
 */
router.beforeEach(async (to) => {
  const userStore = useUserStore()

  if (to.meta.public) {
    return userStore.token ? { path: '/dashboard' } : true
  }

  if (!userStore.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  if (!userStore.userInfo) {
    try {
      await userStore.fetchUserInfo()
    } catch (e) {
      // Token 失效：request 拦截器已处理 401 跳转，这里兜底清态
      userStore.logout()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }

  if (to.meta.permission && !userStore.hasPermission(to.meta.permission)) {
    return { path: '/dashboard' }
  }

  return true
})

export default router
