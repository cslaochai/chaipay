import { createRouter, createWebHashHistory } from 'vue-router'
import guard from './guard'

const routes = [
  { path: '/login', component: () => import('@/views/login/index.vue'), meta: { title: '登录', public: true } },
  {
    path: '/',
    redirect: '/dashboard'
  },
  { path: '/dashboard', component: () => import('@/views/dashboard/index.vue'), meta: { title: '运行总览', perm: 'dashboard:view' } },
  { path: '/flow/global', component: () => import('@/views/flow/GlobalFlow.vue'), meta: { title: '全球跨境结算流向', perm: 'flow:view' } },
  { path: '/flow/domestic', component: () => import('@/views/flow/DomesticFlow.vue'), meta: { title: '国内支付流转', perm: 'flow:view' } },
  { path: '/payments', component: () => import('@/views/payments/index.vue'), meta: { title: '交易', perm: 'payment:view' } },
  { path: '/sandbox', component: () => import('@/views/sandbox/index.vue'), meta: { title: '跨境联调台', perm: 'chaipay:operate' } },
  { path: '/refunds', component: () => import('@/views/refunds/index.vue'), meta: { title: '退款管理', perm: 'refund:view' } },
  { path: '/anomalies', component: () => import('@/views/anomalies/index.vue'), meta: { title: '异常交易', perm: 'anomaly:view' } },
  { path: '/merchants', component: () => import('@/views/merchants/index.vue'), meta: { title: '商户管理', perm: 'merchant:view' } },
  { path: '/merchants/applies', component: () => import('@/views/merchants/applies.vue'), meta: { title: '进件管理', perm: 'merchant:view' } },
  // 代理服务：侧栏三个入口都落在运营视角，代理本人走门户，不共用这两页
  { path: '/agent/merchants', component: () => import('@/views/agent/merchants.vue'), meta: { title: '名下商户', perm: 'agent:merchant:view' } },
  { path: '/agent/commissions', component: () => import('@/views/agent/commissions.vue'), meta: { title: '分佣明细', perm: 'agent:commission:view' } },
  { path: '/agent/settles', component: () => import('@/views/agent/settles.vue'), meta: { title: '代理结算', perm: 'agent:settle:view' } },
  { path: '/notify', component: () => import('@/views/notify/index.vue'), meta: { title: '通知与日志', perm: 'notify:view' } },
  { path: '/risk', component: () => import('@/views/risk/index.vue'), meta: { title: '风控事件', perm: 'risk:view' } },
  { path: '/risk/rules', component: () => import('@/views/risk/rules.vue'), meta: { title: '风控规则', perm: 'risk:view' } },
  { path: '/compliance', component: () => import('@/views/compliance/index.vue'), meta: { title: '合规审核', perm: 'merchant:view' } },
  { path: '/reports', component: () => import('@/views/reports/index.vue'), meta: { title: '报表中心', perm: 'report:view' } },
  { path: '/accounts', component: () => import('@/views/accounts/index.vue'), meta: { title: '支付账户', perm: 'account:view' } },
  { path: '/channels', component: () => import('@/views/channels/index.vue'), meta: { title: '通道与路由', perm: 'channel:view' } },
  { path: '/tickets', component: () => import('@/views/tickets/index.vue'), meta: { title: '客服工单', perm: 'ticket:view' } },
  { path: '/fx', component: () => import('@/views/fx/index.vue'), meta: { title: '汇率与换汇', perm: 'fx:view' } },
  { path: '/declarations', component: () => import('@/views/declarations/index.vue'), meta: { title: '涉外申报', perm: 'declaration:view' } },
  { path: '/settlement', component: () => import('@/views/settlement/index.vue'), meta: { title: '清算与结算', perm: 'settlement:view' } },
  { path: '/settlement/reserve', component: () => import('@/views/settlement/reserve.vue'), meta: { title: '结算保证金', perm: 'settlement:view' } },
  { path: '/subscriptions', component: () => import('@/views/subscriptions/index.vue'), meta: { title: '订阅代扣', perm: 'settlement:view' } },
  { path: '/splits', component: () => import('@/views/splits/index.vue'), meta: { title: '分账', perm: 'settlement:view' } },
  { path: '/recon', component: () => import('@/views/recon/index.vue'), meta: { title: '对账', perm: 'recon:view' } },
  { path: '/recon/rules', component: () => import('@/views/recon/rules.vue'), meta: { title: '对账规则', perm: 'recon:view' } },
  { path: '/recon/cases', component: () => import('@/views/recon/cases.vue'), meta: { title: '差错工单', perm: 'recon:view' } },
  { path: '/fee', component: () => import('@/views/fee/index.vue'), meta: { title: '计费中心', perm: 'fee:view' } },
  { path: '/accounting', component: () => import('@/views/accounting/index.vue'), meta: { title: '会计中心', perm: 'accounting:view' } },
  { path: '/apm', component: () => import('@/views/apm/index.vue'), meta: { title: '本地支付方式', perm: 'apm:view' } },
  { path: '/disputes/flow', component: () => import('@/views/disputes/flow.vue'), meta: { title: '拒付流程', perm: 'dispute:view' } },
  { path: '/disputes', component: () => import('@/views/disputes/index.vue'), meta: { title: '拒付', perm: 'dispute:view' } },
  { path: '/ledger', component: () => import('@/views/ledger/index.vue'), meta: { title: '账本', perm: 'ledger:view' } },

  // 岗位工作台：菜单按角色下发，入口名与落点跟业务岗分开，换账号登录侧栏就不一样
  { path: '/review/payouts', component: () => import('@/views/settlement/index.vue'), meta: { title: '出款单据', perm: 'settlement:view', tab: 'payout-orders' } },
  { path: '/review/reserve', component: () => import('@/views/settlement/reserve.vue'), meta: { title: '保证金释放', perm: 'settlement:view' } },
  { path: '/approvals/tickets', component: () => import('@/views/approvals/tickets.vue'), meta: { title: '审批待办', perm: 'approval:view' } },
  { path: '/approvals/rate', component: () => import('@/views/approvals/rate.vue'), meta: { title: '费率审批', perm: 'merchant:view' } },
  { path: '/approvals/disputes', component: () => import('@/views/disputes/index.vue'), meta: { title: '拒付裁决', perm: 'dispute:view' } },

  { path: '/system/users', component: () => import('@/views/system/users/index.vue'), meta: { title: '用户管理', perm: 'system:user:view' } },
  { path: '/system/roles', component: () => import('@/views/system/roles/index.vue'), meta: { title: '角色权限', perm: 'system:role:view' } },
  { path: '/logs', component: () => import('@/views/logs/index.vue'), meta: { title: '日志', perm: 'log:view' } },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

guard(router)

export default router
