import request from './request'

export default {
  vouchers: (params) => request.get('/accounting/vouchers', { params }),
  lines: (voucherNo) => request.get(`/accounting/vouchers/${voucherNo}/lines`),
  issue: (date) => request.post('/accounting/vouchers/issue', null, { params: { date } }),
  balances: (currency) => request.get('/accounting/balances', { params: { currency } }),
  adjustments: (params) => request.get('/accounting/adjustments', { params }),
  createAdjustment: (body) => request.post('/accounting/adjustments', body),
  auditAdjustment: (adjustNo, approve, remark) =>
    request.post(`/accounting/adjustments/${adjustNo}/audit`, null, { params: { approve, remark } })
}