import request from './request'

export default {
  list: () => request.get('/recon'),
  page: (params) => request.get('/recon/page', { params }),
  run: () => request.post('/recon/run', {}),
  exceptions: () => request.get('/recon/exceptions'),
  exceptionPage: (params) => request.get('/recon/exceptions/page', { params }),
  resolve: (reconId, remark) => request.post(`/recon/${reconId}/resolve`, { remark }),

  // 银行日终对账文件
  bankFetch: (date) => request.post('/bank-recon/fetch', {}, { params: { date } }),
  bankFiles: () => request.get('/bank-recon/files'),
  bankLines: (fileNo) => request.get(`/bank-recon/files/${fileNo}/lines`),
  bankDiffs: (fileNo) => request.get('/bank-recon/diffs', { params: { fileNo } }),
  resolveBankDiff: (id, remark) => request.post(`/bank-recon/diffs/${id}/resolve`, {}, { params: { remark } }),

  // 差错码字典与翻译
  reasonCodes: (scope) => request.get('/reason-codes', { params: { scope } }),
  translateReason: (source, sourceCode) => request.get('/reason-codes/translate', { params: { source, sourceCode } })
}
