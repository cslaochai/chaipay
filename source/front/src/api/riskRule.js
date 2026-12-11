import request from './request'

export default {
  /** 规则列表，每个规则号只显示最新版本 */
  list: () => request.get('/risk/rules'),
  /** 新增或修改：ruleNo / ruleName / ruleGroup / expression / action / priority */
  save: (params) => request.post('/risk/rules', null, { params }),
  /** 启用 / 停用 */
  toggle: (ruleNo) => request.post(`/risk/rules/${ruleNo}/toggle`, {}),
  /** 表达式试算：expression / amount / country / cardBin / riskLevel */
  test: (params) => request.get('/risk/rules/test', { params })
}
