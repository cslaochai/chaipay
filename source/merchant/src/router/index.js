import { createRouter, createWebHashHistory } from 'vue-router'
import guard from './guard'

/**
 * 商户中心：只挂商户自助页面，权限点全部 mch:**，与运营台（5176）分开部署。
 * 路由保留 /mch 前缀，是因为菜单由后端 sys_menu 下发（/mch/dashboard…），
 * 两边共用同一份菜单数据，这里不再二次映射。
 */
const routes = [
  { path: '/login', component: () => import('@/views/login/index.vue'), meta: { title: '登录', public: true } },
  { path: '/', redirect: '/mch/dashboard' },
  { path: '/mch/dashboard', component: () => import('@/views/mch/Dashboard.vue'), meta: { title: '账户总览', perm: 'mch:dashboard:view' } },
  { path: '/mch/payments', component: () => import('@/views/mch/Payments.vue'), meta: { title: '交易与退款', perm: 'mch:trade:view' } },
  { path: '/mch/bills', component: () => import('@/views/mch/Bills.vue'), meta: { title: '对账与账单', perm: 'mch:recon:view' } },
  { path: '/mch/accounts', component: () => import('@/views/mch/Accounts.vue'), meta: { title: '账户与结算', perm: 'mch:account:view' } },
  { path: '/mch/disputes', component: () => import('@/views/mch/Disputes.vue'), meta: { title: '拒付与争议', perm: 'mch:dispute:view' } },
  { path: '/:pathMatch(.*)*', redirect: '/mch/dashboard' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

guard(router)

export default router