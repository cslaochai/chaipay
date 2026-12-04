import { createRouter, createWebHashHistory } from 'vue-router'

const routes = [
  { path: '/', redirect: '/dashboard' },
  { path: '/dashboard', component: () => import('./views/Dashboard.vue'), meta: { title: '运行总览' } },
  { path: '/payments', component: () => import('./views/Payments.vue'), meta: { title: '交易' } },
  { path: '/channels', component: () => import('./views/Channels.vue'), meta: { title: '通道与路由' } },
  { path: '/fx', component: () => import('./views/Fx.vue'), meta: { title: '汇率与锁汇' } },
  { path: '/settlement', component: () => import('./views/Settlement.vue'), meta: { title: '清算' } },
  { path: '/recon', component: () => import('./views/Recon.vue'), meta: { title: '对账' } },
  { path: '/disputes', component: () => import('./views/Disputes.vue'), meta: { title: '拒付' } },
  { path: '/ledger', component: () => import('./views/Ledger.vue'), meta: { title: '账本' } }
]

export default createRouter({
  history: createWebHashHistory(),
  routes
})
