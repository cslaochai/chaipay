import request from './request'

/** 拒付流程：调单 → 拒付 → 举证 → 仲裁 → 结案 */
export default {
  stages: (disputeNo) => request.get(`/disputes/flow/${disputeNo}/stages`),
  open: (disputeNo, note) => request.post(`/disputes/flow/${disputeNo}/open`, null, { params: { note } }),
  chargeback: (disputeNo, note) => request.post(`/disputes/flow/${disputeNo}/chargeback`, null, { params: { note } }),
  represent: (disputeNo, evidence, amountMinor) =>
    request.post(`/disputes/flow/${disputeNo}/represent`, null, { params: { evidence, amountMinor } }),
  representments: (disputeNo) => request.get(`/disputes/flow/${disputeNo}/representments`),
  arbitrate: (disputeNo, scheme) => request.post(`/disputes/flow/${disputeNo}/arbitrate`, null, { params: { scheme } }),
  decide: (arbitrationNo, result, note) =>
    request.post(`/disputes/flow/arbitrations/${arbitrationNo}/decide`, null, { params: { result, note } }),
  arbitrations: (disputeNo) => request.get(`/disputes/flow/${disputeNo}/arbitrations`),
  expireOverdue: () => request.post('/disputes/flow/expire-overdue', {})
}