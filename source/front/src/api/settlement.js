import request from './request'

export default {
  list: (params) => request.get('/settlements', { params }),
  batch: (batchNo) => request.get(`/settlements/${batchNo}`),
  run: () => request.post('/settlements/run', {}),
  items: (batchNo) => request.get(`/settlements/${batchNo}/items`),
  /** 手动推进中间态批次：确认净额 → 银行入账 → 平台记账 */
  advance: (batchNo) => request.post(`/settlements/${batchNo}/advance`, {}),
  payables: (params) => request.get('/settlements/payables', { params }),
  statements: () => request.get('/settlements/statements'),
  statementsPage: (params) => request.get('/settlements/statements/page', { params }),
  payouts: () => request.get('/settlements/payouts'),
  payoutsPage: (params) => request.get('/settlements/payouts/page', { params }),
  payout: (merchantNo, currency) =>
    request.post('/settlements/payout', null, { params: { merchantNo, currency } }),

  /* 出款单：生成 → 提交复核 → 复核通过（提交银行）→ 到账 / 失败 / 退票 */
  payoutOrders: () => request.get('/settlements/payout-orders'),
  payoutOrderItems: (payoutNo) => request.get(`/settlements/payout-orders/${payoutNo}/items`),
  payoutApprovals: (payoutNo) => request.get(`/settlements/payout-orders/${payoutNo}/approvals`),
  createPayoutOrder: (merchantNo, currency) =>
    request.post('/settlements/payout-orders', null, { params: { merchantNo, currency } }),
  submitPayoutOrder: (payoutNo) => request.post(`/settlements/payout-orders/${payoutNo}/submit`, {}),
  approvePayoutOrder: (payoutNo, remark) =>
    request.post(`/settlements/payout-orders/${payoutNo}/approve`, { remark }),
  rejectPayoutOrder: (payoutNo, remark) =>
    request.post(`/settlements/payout-orders/${payoutNo}/reject`, { remark }),
  completePayoutOrder: (payoutNo) => request.post(`/settlements/payout-orders/${payoutNo}/complete`, {}),
  failPayoutOrder: (payoutNo, reason) =>
    request.post(`/settlements/payout-orders/${payoutNo}/fail`, null, { params: { reason } }),
  returnPayoutOrder: (payoutNo, reason) =>
    request.post(`/settlements/payout-orders/${payoutNo}/return`, null, { params: { reason } }),
  payoutFileUrl: (payoutNo) => `/api/settlements/payout-orders/${payoutNo}/file`,

  /* 结算政策 */
  schedules: () => request.get('/settlements/schedules'),
  saveSchedule: (payload) => request.post('/settlements/schedules', null, { params: payload }),
  toggleSchedule: (scheduleNo) => request.post(`/settlements/schedules/${scheduleNo}/toggle`, {})
}
