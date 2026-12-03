/**
 * 侧边菜单树（W1.4.3）：与《02-架构设计》8.1 页面结构一致。
 * permission 对应 sys_permission 权限码；无 permission 的菜单登录即可访问。
 * 路由占位页由 router/index.js 依据本结构自动生成。
 */
export const menuTree = [
  { title: '工作台', path: '/dashboard', icon: 'HomeFilled' },
  {
    title: '我的办公',
    children: [
      { title: '我的任务', path: '/task', permission: 'task:list' },
      { title: '待办事项', path: '/todo', permission: 'approval:todo' },
      { title: '日程管理', path: '/schedule', permission: 'schedule:list' },
      { title: '文件管理', path: '/file', permission: 'file:list' }
    ]
  },
  {
    title: 'AI 智能助手',
    children: [
      { title: 'AI 对话', path: '/ai/chat', permission: 'agent:execute' },
      { title: '智能任务创建', path: '/ai/create', permission: 'task:create' },
      { title: 'Agent 执行中心', path: '/ai/center', permission: 'agent:execute' },
      { title: '执行历史', path: '/ai/history', permission: 'agent:execute' }
    ]
  },
  {
    title: '工作流程',
    children: [
      { title: '我的申请', path: '/approval/mine', permission: 'approval:submit' },
      { title: '待我审批', path: '/approval/todo', permission: 'approval:todo' },
      { title: '审批记录', path: '/approval/record', permission: 'approval:list' }
    ]
  },
  {
    title: '团队协作',
    children: [
      { title: '部门任务', path: '/team/task', permission: 'task:list' },
      { title: '团队日历', path: '/team/calendar', permission: 'schedule:list' },
      { title: '团队工作量', path: '/team/workload', permission: 'stats:view' }
    ]
  },
  {
    title: '系统管理',
    children: [
      { title: '用户管理', path: '/system/user', permission: 'user:list' },
      { title: '部门管理', path: '/system/dept', permission: 'dept:list' },
      { title: '角色权限', path: '/system/role', permission: 'role:list' },
      { title: '工作流配置', path: '/system/workflow', permission: 'config:list' },
      { title: 'Agent 配置', path: '/system/agent-config', permission: 'agent:config' },
      { title: '数据统计', path: '/system/stats', permission: 'stats:view' },
      { title: '操作日志', path: '/system/log', permission: 'log:list' }
    ]
  }
]

/** 展平菜单树为叶子节点列表（供路由生成使用） */
export function flattenMenu(tree = menuTree) {
  return tree.flatMap((item) => (item.children ? flattenMenu(item.children) : [item]))
}
