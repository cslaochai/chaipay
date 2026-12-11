import { createRouter, createWebHashHistory } from 'vue-router'
import guard from './guard'

const routes = [
  { path: '/login', component: () => import('@/views/login/index.vue'), meta: { title: '登录', public: true } },
  {
    path: '/',
    // 两类主体落点不同：商户进自己的控制台，平台岗进运营台
    redirect: () => (JSON.parse(localStorage.getItem('chaipay.user') || '{}').subjectType === 'MERCHANT'
      ? '/mch/dashboard'
      : '/dashboard')
  },
  { path: '/dashboard', component: () => import('@/views/dashboard/index.vue'), meta: { title: '运行总览', perm: 'dashboard:view' } },
  { path: '/flow/global', component: () => import('@/views/flow/GlobalFlow.vue'), meta: { title: '全球跨境结算流向', perm: 'flow:view' } },
  { path: '/flow/domestic', component: () => import('@/views/flow/DomesticFlow.vue'), meta: { title: '国内支付流转', perm: 'flow:view' } },
  { path: '/payments', component: () => import('@/views/payments/index.vue'), meta: { title: '交易', perm: 'payment:view' } },
  { path: '/refunds', component: () => import('@/views/refunds/index.vue'), meta: { title: '退款管理', perm: 'refund:view' } },
  { path: '/anomalies', component: () => import('@/views/anomalies/index.vue'), meta: { title: '异常交易', perm: 'anomaly:view' } },
  { path: '/merchants', component: () => import('@/views/merchants/index.vue'), meta: { title: '商户管理', perm: 'merchant:view' } },
  { path: '/merchants/applies', component: () => import('@/views/merchants/applies.vue'), meta: { title: '进件管理', perm: 'merchant:view' } },
  { path: '/notify', component: () => import('@/views/notify/index.vue'), meta: { title: '通知与日志', perm: 'notify:view' } },
  { path: '/risk', component: () => import('@/views/risk/index.vue'), meta: { title: '风控事件', perm: 'risk:view' } },
  { path: '/risk/rules', component: () => import('@/views/risk/rules.vue'), meta: { title: '风控规则', perm: 'risk:view' } },
  { path: '/reports', component: () => import('@/views/reports/index.vue'), meta: { title: '报表中心', perm: 'report:view' } },
  { path: '/chaipay', component: () => import('@/views/chaipay/index.vue'), meta: { title: '财付宝支付', perm: 'chaipay:view' } },
  { path: '/accounts', component: () => import('@/views/accounts/index.vue'), meta: { title: '支付账户', perm: 'account:view' } },
  { path: '/channels', component: () => import('@/views/channels/index.vue'), meta: { title: '通道与路由', perm: 'channel:view' } },
  { path: '/tickets', component: () => import('@/views/tickets/index.vue'), meta: { title: '客服工单', perm: 'ticket:view' } },
  { path: '/fx', component: () => import('@/views/fx/index.vue'), meta: { title: '汇率与锁汇', perm: 'fx:view' } },
  { path: '/settlement', component: () => import('@/views/settlement/index.vue'), meta: { title: '清算与结算', perm: 'settlement:view' } },
  { path: '/settlement/reserve', component: () => import('@/views/settlement/reserve.vue'), meta: { title: '结算保证金', perm: 'settlement:view' } },
  { path: '/recon', component: () => import('@/views/recon/index.vue'), meta: { title: '对账', perm: 'recon:view' } },
  { path: '/disputes', component: () => import('@/views/disputes/index.vue'), meta: { title: '拒付', perm: 'dispute:view' } },
  { path: '/ledger', component: () => import('@/views/ledger/index.vue'), meta: { title: '账本', perm: 'ledger:view' } },

  { path: '/system/users', component: () => import('@/views/system/users/index.vue'), meta: { title: '用户管理', perm: 'system:user:view' } },
  { path: '/system/roles', component: () => import('@/views/system/roles/index.vue'), meta: { title: '角色权限', perm: 'system:role:view' } },
  { path: '/system/login-logs', component: () => import('@/views/system/logs/index.vue'), meta: { title: '登录日志', perm: 'system:log:view' } },
  { path: '/system/audit', component: () => import('@/views/system/audit/index.vue'), meta: { title: '操作审计', perm: 'audit:view' } },

  // 商户自助控制台：只挂 mch:** 权限点，与运营台菜单互不可见
  { path: '/mch/dashboard', component: () => import('@/views/mch/Dashboard.vue'), meta: { title: '账户总览', perm: 'mch:dashboard:view' } },
  { path: '/mch/payments', component: () => import('@/views/mch/Payments.vue'), meta: { title: '交易与退款', perm: 'mch:trade:view' } },
  { path: '/mch/bills', component: () => import('@/views/mch/Bills.vue'), meta: { title: '对账与账单', perm: 'mch:recon:view' } },
  { path: '/mch/accounts', component: () => import('@/views/mch/Accounts.vue'), meta: { title: '账户与结算', perm: 'mch:account:view' } },
  { path: '/mch/disputes', component: () => import('@/views/mch/Disputes.vue'), meta: { title: '拒付与争议', perm: 'mch:dispute:view' } }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

guard(router)

export default router
