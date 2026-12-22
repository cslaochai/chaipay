import request from './request'

/** 列表接口统一返回 { list, total, pageNum, pageSize, pages }，页面只用得到行数据 */
const rows = (page) => (Array.isArray(page) ? page : (page?.list || []))

/**
 * 支付账户接口。金额一律「分」，前端只在提交前用 decimals 换算，
 * 不在组件里各处 Math.round 一遍——那是账对不平的常见来源。
 */
export default {
  accounts: (params) => request.get('/chaipay/accounts', { params }),
  accountsPage: (params) => request.get('/chaipay/accounts/page', { params }),
  summary: () => request.get('/chaipay/account-tools/summary'),
  open: (body) => request.post('/chaipay/accounts', body),
  detail: (accountNo) => request.get(`/chaipay/accounts/${accountNo}`),
  txns: (accountNo, pageSize = 30) =>
    request.get(`/chaipay/accounts/${accountNo}/txns`, { params: { pageNum: 1, pageSize } }).then(rows),
  freeze: (accountNo, body) => request.post(`/chaipay/accounts/${accountNo}/freeze`, body),
  unfreeze: (accountNo, body) => request.post(`/chaipay/accounts/${accountNo}/unfreeze`, body),
  debit: (accountNo, body) => request.post(`/chaipay/accounts/${accountNo}/debit`, body),
  pay: (accountNo, body) => request.post(`/chaipay/accounts/${accountNo}/pay`, body),

  recharges: (accountNo, pageSize = 30) =>
    request.get('/chaipay/recharges', { params: { accountNo, pageNum: 1, pageSize } }).then(rows),
  createRecharge: (body) => request.post('/chaipay/recharges', body),
  confirmRecharge: (rechargeNo, channelTxnNo) =>
    request.post(`/chaipay/recharges/${rechargeNo}/confirm`, { channelTxnNo }),
  closeRecharge: (rechargeNo, reason) => request.post(`/chaipay/recharges/${rechargeNo}/close`, {}, { params: { reason } }),

  withdraws: (accountNo, pageSize = 30) =>
    request.get('/chaipay/withdraws', { params: { accountNo, pageNum: 1, pageSize } }).then(rows),
  applyWithdraw: (body) => request.post('/chaipay/withdraws', body),
  settleWithdraw: (withdrawNo) => request.post(`/chaipay/withdraws/${withdrawNo}/settle`, {}),
  failWithdraw: (withdrawNo, reason) => request.post(`/chaipay/withdraws/${withdrawNo}/fail`, {}, { params: { reason } }),

  recon: () => request.get('/chaipay/account-tools/recon')
}
