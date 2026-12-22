import request from './request'

export default {
  list: () => request.get('/disputes'),
  page: (params) => request.get('/disputes/page', { params }),
  open: (intentNo, reasonCode) =>
    request.post(`/disputes?intentNo=${encodeURIComponent(intentNo)}&reasonCode=${encodeURIComponent(reasonCode || '')}`, {}),
  evidence: (disputeNo, note) => request.post(`/disputes/${disputeNo}/evidence`, { note }),
  resolve: (disputeNo, won) => request.post(`/disputes/${disputeNo}/resolve?won=${won}`, {})
}
