import request from './request'

/**
 * 支付账户接口。金额一律「分」，前端只在提交前用 decimals 换算，
 * 不在组件里各处 Math.round 一遍——那是账对不平的常见来源。
 */
export default {
  accounts: (ownerType) => request.get('/chaipay/accounts', { params: { ownerType } }),
  open: (body) => request.post('/chaipay/accounts', body),
  detail: (accountNo) => request.get(`/chaipay/accounts/${accountNo}`),
  txns: (accountNo, limit = 30) => request.get(`/chaipay/accounts/${accountNo}/txns`, { params: { limit } }),
  freeze: (accountNo, body) => request.post(`/chaipay/accounts/${accountNo}/freeze`, body),
  unfreeze: (accountNo, body) => request.post(`/chaipay/accounts/${accountNo}/unfreeze`, body),
  debit: (accountNo, body) => request.post(`/chaipay/accounts/${accountNo}/debit`, body),
  pay: (accountNo, body) => request.post(`/chaipay/accounts/${accountNo}/pay`, body),

  recharges: (accountNo, limit = 30) => request.get('/chaipay/recharges', { params: { accountNo, limit } }),
  createRecharge: (body) => request.post('/chaipay/recharges', body),
  confirmRecharge: (rechargeNo, channelTxnNo) =>
    request.post(`/chaipay/recharges/${rechargeNo}/confirm`, { channelTxnNo }),
  closeRecharge: (rechargeNo, reason) => request.post(`/chaipay/recharges/${rechargeNo}/close`, {}, { params: { reason } }),

  withdraws: (accountNo, limit = 30) => request.get('/chaipay/withdraws', { params: { accountNo, limit } }),
  applyWithdraw: (body) => request.post('/chaipay/withdraws', body),
  settleWithdraw: (withdrawNo) => request.post(`/chaipay/withdraws/${withdrawNo}/settle`, {}),
  failWithdraw: (withdrawNo, reason) => request.post(`/chaipay/withdraws/${withdrawNo}/fail`, {}, { params: { reason } }),

  recon: () => request.get('/chaipay/account-tools/recon'),
  sim: (scene, params = {}) => request.post('/chaipay/account-tools/sim', null, { params: { scene, ...params } })
}
