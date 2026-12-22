import request from './request'

export default {
  /** 按币种汇总在扣与已释放 */
  summary: () => request.get('/settlements/reserves/summary'),
  /** 暂扣列表：merchantNo / status */
  holds: (params) => request.get('/settlements/reserves', { params }),
  holdsPage: (params) => request.get('/settlements/reserves/page', { params }),
  /** 释放流水 */
  releases: (params) => request.get('/settlements/reserves/releases', { params }),
  releasesPage: (params) => request.get('/settlements/reserves/releases/page', { params }),
  /** 手工暂扣：merchantNo / currency / amountMinor / holdType / reason */
  accrue: (params) => request.post('/settlements/reserves/accrue', null, { params }),
  /** 按清算批次计提 */
  accrueBatch: (batchNo) => request.post(`/settlements/reserves/accrue/batch/${batchNo}`, {}),
  /** 申请释放单笔暂扣：只生成审批工单，需风控审批通过才释放 */
  applyRelease: (holdNo, reason) =>
    request.post(`/settlements/reserves/${holdNo}/apply-release`, null, { params: { reason } }),
  /** 到期批量释放 */
  releaseDue: () => request.post('/settlements/reserves/release-due', {}),
  /** 维护商户留存比例与观察天数 */
  setPolicy: (merchantNo, params) =>
    request.patch(`/merchants/${merchantNo}/reserve`, null, { params })
}
