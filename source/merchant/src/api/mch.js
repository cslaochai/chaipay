import request from './request'

/**
 * 商户自助控制台接口。
 *
 * 这里所有请求都不带 merchantNo：后端按登录令牌里的主体号取商户，
 * 前端即使拼参数也越不过去，控制台不需要自己再做一次隔离。
 */
export default {
  profile: () => request.get('/mch/profile'),
  overview: () => request.get('/mch/overview'),
  payments: params => request.get('/mch/payments', { params }),
  payment: intentNo => request.get(`/mch/payments/${encodeURIComponent(intentNo)}`),
  refund: (intentNo, payload) => request.post(`/mch/payments/${encodeURIComponent(intentNo)}/refund`, payload),
  refunds: params => request.get('/mch/refunds', { params }),
  statements: () => request.get('/mch/statements'),
  payouts: () => request.get('/mch/payouts'),
  accounts: () => request.get('/mch/accounts'),
  bill: month => request.get('/mch/bills', { params: { month }, responseType: 'blob' }),

  // 结算卡（提现账户）
  settleCards: () => request.get('/mch/settle-accounts'),
  submitSettleCard: payload => request.post('/mch/settle-accounts', payload),

  // 子账号
  users: () => request.get('/mch/users'),
  createUser: payload => request.post('/mch/users', payload),
  updateUserStatus: (id, status) => request.patch(`/mch/users/${id}/status`, null, { params: { status } }),
  resetUserPassword: (id, password) => request.post(`/mch/users/${id}/password`, { password }),

  // 开发者设置
  developer: () => request.get('/mch/developer'),
  updateWebhook: webhookUrl => request.post('/mch/developer/webhook', { webhookUrl }),
  resetSecret: () => request.post('/mch/developer/secret'),

  // 结算设置（周期 / 自动打款 / 起结金额）
  settlementSettings: () => request.get('/mch/settlement-settings'),
  updateSettlementSettings: payload => request.post('/mch/settlement-settings', payload),

  // 报表导出：与交易页同条件
  exportPayments: params => request.get('/mch/reports/payments.csv', { params, responseType: 'blob' }),

  // 开发者：事件投递日志与重发
  webhookEvents: () => request.get('/mch/developer/events'),
  resendEvent: eventId => request.post(`/mch/developer/events/${encodeURIComponent(eventId)}/resend`),

  // 拒付
  disputes: () => request.get('/mch/disputes'),
  submitEvidence: (disputeNo, note) => request.post(`/mch/disputes/${encodeURIComponent(disputeNo)}/evidence`, { note }),
  acceptDispute: disputeNo => request.post(`/mch/disputes/${encodeURIComponent(disputeNo)}/accept`)
}