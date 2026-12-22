import request from './request'

export default {
  list: (params) => request.get('/refunds', { params }),
  /** 退款分页：返回 { list, total, pageNum, pageSize, pages } */
  page: (params) => request.get('/refunds/page', { params }),
  /** 退款概览：同时间窗口内的总笔数、成功、失败、金额 */
  summary: (hours) => request.get('/refunds/summary', { params: { hours } }),
  /** 代客退款：必须挂客服工单号，超过复核线返回 pendingApproval=true */
  apply: (body) => request.post('/refunds/apply', body)
}
