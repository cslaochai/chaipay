import { createRouter, createWebHashHistory } from 'vue-router'
import guard from './guard'

/**
 * 商户中心：只挂商户自助页面。
 *
 * <p>菜单不再由后端 sys_menu 下发——商户端固定这五个页面，一个商户一个账号，
 * 侧栏直接读前端常量（lib/menus.js），两边路径保持一致，免得各写一套。
 * 页面地址仍是 /mch/*，与后端 /api/mch/** 一一对应，查日志时好对。
 */
const routes = [
  { path: '/login', component: () => import('@/views/login/index.vue'), meta: { title: '登录', public: true } },
  { path: '/', redirect: '/mch/dashboard' },
  { path: '/mch/dashboard', component: () => import('@/views/mch/Dashboard.vue'), meta: { title: '账户总览' } },
  { path: '/mch/payments', component: () => import('@/views/mch/Payments.vue'), meta: { title: '交易与退款' } },
  { path: '/mch/bills', component: () => import('@/views/mch/Bills.vue'), meta: { title: '对账与账单' } },
  { path: '/mch/accounts', component: () => import('@/views/mch/Accounts.vue'), meta: { title: '账户与结算' } },
  { path: '/mch/disputes', component: () => import('@/views/mch/Disputes.vue'), meta: { title: '拒付与争议' } },
  { path: '/:pathMatch(.*)*', redirect: '/mch/dashboard' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

guard(router)

export default router