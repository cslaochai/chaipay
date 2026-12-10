import { createRouter, createWebHashHistory } from 'vue-router'
import guard from './guard'

const routes = [
  { path: '/', redirect: '/dashboard' },
  { path: '/dashboard', component: () => import('@/views/dashboard/index.vue'), meta: { title: '运行总览' } },
  { path: '/flow/global', component: () => import('@/views/flow/GlobalFlow.vue'), meta: { title: '全球跨境结算流向' } },
  { path: '/flow/domestic', component: () => import('@/views/flow/DomesticFlow.vue'), meta: { title: '国内支付流转' } },
  { path: '/payments', component: () => import('@/views/payments/index.vue'), meta: { title: '交易' } },
  { path: '/refunds', component: () => import('@/views/refunds/index.vue'), meta: { title: '退款管理' } },
  { path: '/anomalies', component: () => import('@/views/anomalies/index.vue'), meta: { title: '异常交易' } },
  { path: '/merchants', component: () => import('@/views/merchants/index.vue'), meta: { title: '商户管理' } },
  { path: '/notify', component: () => import('@/views/notify/index.vue'), meta: { title: '通知与日志' } },
  { path: '/risk', component: () => import('@/views/risk/index.vue'), meta: { title: '风控事件' } },
  { path: '/chaipay', component: () => import('@/views/chaipay/index.vue'), meta: { title: '财付宝支付' } },
  { path: '/accounts', component: () => import('@/views/accounts/index.vue'), meta: { title: '支付账户' } },
  { path: '/channels', component: () => import('@/views/channels/index.vue'), meta: { title: '通道与路由' } },
  { path: '/fx', component: () => import('@/views/fx/index.vue'), meta: { title: '汇率与锁汇' } },
  { path: '/settlement', component: () => import('@/views/settlement/index.vue'), meta: { title: '清算与结算' } },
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
