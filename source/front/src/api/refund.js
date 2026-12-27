import request from './request'

export default {
  list: (params) => request.get('/refunds', { params }),
  /** 退款台账：平台代客 + 商户自主两张来源合并，返回 { list, total, pageNum, pageSize, pages } */
  ledger: (params) => request.get('/refunds/ledger', { params }),
  /** 台账页头汇总：同条件的笔数、成功、待审批、失败 */
  ledgerSummary: (params) => request.get('/refunds/ledger/summary', { params }),
  /** 代客退款：必须挂客服工单号，超过复核线返回 pendingApproval=true */
  apply: (body) => request.post('/refunds/apply', body)
}
