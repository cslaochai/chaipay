import request from './request'

/** 对账运营：规则、任务、差错工单、文件模板 */
export default {
  rules: () => request.get('/recon/ops/rules'),
  saveRule: (body) => request.post('/recon/ops/rules', body),
  toggleRule: (ruleNo) => request.post(`/recon/ops/rules/${ruleNo}/toggle`, {}),
  tasks: (date) => request.get('/recon/ops/tasks', { params: { date } }),
  runTask: (params) => request.post('/recon/ops/tasks', null, { params }),
  replies: (caseNo) => request.get(`/recon/ops/cases/${caseNo}/replies`),
  addReply: (caseNo, content) => request.post(`/recon/ops/cases/${caseNo}/replies`, null, { params: { content } }),
  autoClose: (caseNo) => request.post(`/recon/ops/cases/${caseNo}/auto-close`, {}),
  templates: () => request.get('/recon/ops/templates'),
  saveTemplate: (body) => request.post('/recon/ops/templates', body)
}