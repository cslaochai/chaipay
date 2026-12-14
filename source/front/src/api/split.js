import request from './request'

/** 分账：规则、接收方、执行、明细 */
export default {
  rules: (limit = 50) => request.get('/splits/rules', { params: { limit } }),
  createRule: (payload) => request.post('/splits/rules', payload),
  receivers: (ruleNo) => request.get(`/splits/rules/${ruleNo}/receivers`),
  closeRule: (ruleNo) => request.post(`/splits/rules/${ruleNo}/close`),
  execute: (intentNo) => request.post('/splits/execute', null, { params: { intentNo } }),
  records: (merchantNo, limit = 100) => request.get('/splits/records', { params: { merchantNo, limit } }),

  // 接收方结算
  settle: (date) => request.post('/splits/settle', null, { params: { date } }),
  settlements: (status, limit = 100) => request.get('/splits/settlements', { params: { status, limit } }),
  paySettlement: (settleNo) => request.post(`/splits/settlements/${settleNo}/pay`)
}