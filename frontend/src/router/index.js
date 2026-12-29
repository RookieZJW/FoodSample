import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { canVisit } from '../utils/permissions'
import DesktopLayout from '../layouts/DesktopLayout.vue'
import MobileLayout from '../layouts/MobileLayout.vue'

const routes = [
  { path: '/login', name: 'login', component: () => import('../views/Login.vue') },
  {
    path: '/', component: DesktopLayout, redirect: '/dashboard',
    children: [
      { path: 'dashboard', component: () => import('../views/Dashboard.vue'), meta: { title: '运行概览' } },
      { path: 'expectations', component: () => import('../views/Expectations.vue'), meta: { title: '应留清单' } },
      { path: 'samples', component: () => import('../views/Samples.vue'), meta: { title: '留样台账' } },
      { path: 'recipes', component: () => import('../views/Recipes.vue'), meta: { title: '菜谱管理' } },
      { path: 'alerts', component: () => import('../views/Alerts.vue'), meta: { title: '告警中心' } },
      { path: 'telemetry', component: () => import('../views/Telemetry.vue'), meta: { title: '温控监测' } },
      { path: 'trace', component: () => import('../views/Trace.vue'), meta: { title: '全链追溯' } },
      { path: 'audit', component: () => import('../views/Audit.vue'), meta: { title: '存证审计' } },
      { path: 'master', component: () => import('../views/Master.vue'), meta: { title: '基础档案' } }
    ]
  },
  {
    path: '/m', component: MobileLayout, redirect: '/m/home',
    children: [
      { path: 'home', component: () => import('../views/mobile/MHome.vue'), meta: { title: '留样工作台' } },
      { path: 'expectations', component: () => import('../views/mobile/MExpectations.vue'), meta: { title: '应留清单' } },
      { path: 'register', component: () => import('../views/mobile/MRegister.vue'), meta: { title: '扫码留样登记' } },
      { path: 'destroy', component: () => import('../views/mobile/MDestroy.vue'), meta: { title: '到期销毁' } },
      { path: 'approve', component: () => import('../views/mobile/MApprove.vue'), meta: { title: '补录审批' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
]

const router = createRouter({ history: createWebHistory(), routes })
router.beforeEach((to, from, next) => {
  const auth = useAuthStore()
  if (to.path !== '/login' && !auth.token) return next('/login')
  if (to.path === '/login' && auth.token) {
    return next(window.innerWidth <= 768 ? '/m/home' : '/dashboard')
  }
  // 按角色拦截越权路径：例如留样员直接输入 /audit、经理访问存证审计都会被拦下
  const role = auth.user?.roleCode
  if (to.path !== '/login' && role && !canVisit(role, to.path)) {
    return next('/dashboard')
  }
  next()
})
export default router
