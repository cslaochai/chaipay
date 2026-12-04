import { createRouter, createWebHashHistory } from 'vue-router'
import guard from './guard'

const routes = [
  { path: '/', redirect: '/dashboard' },
  { path: '/dashboard', component: () => import('@/views/dashboard/index.vue'), meta: { title: '运行总览' } },
  { path: '/payments', component: () => import('@/views/payments/index.vue'), meta: { title: '交易' } },
  { path: '/chaipay', component: () => import('@/views/chaipay/index.vue'), meta: { title: 'chaipay 支付' } },
  { path: '/accounts', component: () => import('@/views/accounts/index.vue'), meta: { title: '支付账户' } },
  { path: '/channels', component: () => import('@/views/channels/index.vue'), meta: { title: '通道与路由' } },
  { path: '/fx', component: () => import('@/views/fx/index.vue'), meta: { title: '汇率与锁汇' } },
  { path: '/settlement', component: () => import('@/views/settlement/index.vue'), meta: { title: '清算' } },
  { path: '/recon', component: () => import('@/views/recon/index.vue'), meta: { title: '对账' } },
  { path: '/disputes', component: () => import('@/views/disputes/index.vue'), meta: { title: '拒付' } },
  { path: '/ledger', component: () => import('@/views/ledger/index.vue'), meta: { title: '账本' } }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

guard(router)

export default router
