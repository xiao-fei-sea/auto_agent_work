import { createRouter, createWebHistory } from 'vue-router'

// 路由骨架：登录页与主布局在 W1.4（第 5 天）补充，见《05-开发计划》
const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      name: 'home',
      component: () => import('../views/home/Index.vue')
    }
  ]
})

export default router
