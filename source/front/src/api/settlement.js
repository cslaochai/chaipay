import request from './request'

export default {
  list: () => request.get('/settlements'),
  run: () => request.post('/settlements/run', {}),
  items: (batchNo) => request.get(`/settlements/${batchNo}/items`),
  payables: () => request.get('/settlements/payables'),
  statements: () => request.get('/settlements/statements'),
  payouts: () => request.get('/settlements/payouts'),
  payout: (merchantNo, currency) =>
    request.post('/settlements/payout', null, { params: { merchantNo, currency } }),

  /* 出款单：生成 → 提交银行 → 到账 / 失败 / 退票 */
  payoutOrders: () => request.get('/settlements/payout-orders'),
  payoutOrderItems: (payoutNo) => request.get(`/settlements/payout-orders/${payoutNo}/items`),
  createPayoutOrder: (merchantNo, currency) =>
    request.post('/settlements/payout-orders', null, { params: { merchantNo, currency } }),
  submitPayoutOrder: (payoutNo) => request.post(`/settlements/payout-orders/${payoutNo}/submit`, {}),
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
