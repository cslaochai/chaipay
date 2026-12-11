import request from './request'

export default {
  /** 全量列表，仅内部/兼容使用，后台页面走 page */
  list: () => request.get('/merchants'),
  /** 分页检索：keyword / country / status / pageNum / pageSize */
  page: (params) => request.get('/merchants/page', { params }),
  /** 下拉选项，按关键字远程检索 */
  options: (keyword, limit = 20) => request.get('/merchants/options', { params: { keyword, limit } }),
  detail: (merchantNo) => request.get(`/merchants/${merchantNo}`),
  create: (body) => request.post('/merchants', body),
  updateStatus: (merchantNo, status) =>
    request.patch(`/merchants/${merchantNo}/status`, null, { params: { status } }),
  /** 费率变更：提交后待审核，不再直接改商户费率 */
  submitRateChange: (merchantNo, body) => request.post(`/merchants/${merchantNo}/rate-changes`, body),
  rateChanges: (params) => request.get('/merchants/rate-changes', { params }),
  merchantRateChanges: (merchantNo, params) =>
    request.get(`/merchants/${merchantNo}/rate-changes`, { params }),
  pendingRateChangeCount: () => request.get('/merchants/rate-changes/pending-count'),
  approveRateChange: (changeNo, body) =>
    request.post(`/merchants/rate-changes/${changeNo}/approve`, body || {}),
  rejectRateChange: (changeNo, body) =>
    request.post(`/merchants/rate-changes/${changeNo}/reject`, body || {}),

  /** 商户账户汇总：资金、结算卡、子账号 */
  accountSummary: (merchantNo) => request.get(`/platform/merchant-accounts/${merchantNo}`),
  /** 审核商户提交的结算卡 */
  reviewSettleCard: (merchantNo, cardId, approve, note) =>
    request.post(`/platform/merchant-accounts/${merchantNo}/settle-cards/${cardId}/review`,
      null, { params: { approve, note } })
}