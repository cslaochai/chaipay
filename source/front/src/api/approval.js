import request from './request'

export default {
  /** 工单列表：status / bizType */
  list: (params) => request.get('/approvals/tickets', { params }),
  /** 待审批数量 */
  waitingCount: () => request.get('/approvals/tickets/waiting-count'),
  /** 某张业务单据的审批历史：bizType / bizNo */
  history: (params) => request.get('/approvals/tickets/history', { params }),
  /** 审批通过 */
  approve: (ticketNo, remark) =>
    request.post(`/approvals/tickets/${ticketNo}/approve`, remark ? { remark } : null),
  /** 驳回，原因必填 */
  reject: (ticketNo, remark) => request.post(`/approvals/tickets/${ticketNo}/reject`, { remark }),
  /** 申请人撤回 */
  cancel: (ticketNo) => request.post(`/approvals/tickets/${ticketNo}/cancel`, {})
}
