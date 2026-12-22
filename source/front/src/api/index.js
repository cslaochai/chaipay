import request from './request'
import dashboard from './dashboard'
import merchant from './merchant'
import payment from './payment'
import channel from './channel'
import fx from './fx'
import settlement from './settlement'
import recon from './recon'
import dispute from './dispute'
import ledger from './ledger'
import chaipay from './chaipay'
import risk from './risk'
import refund from './refund'
import notify from './notify'
import mapflow from './mapflow'
import approval from './approval'

/**
 * 汇总出口。页面按需引用具体域模块（import paymentApi from '@/api/payment'），
 * 这里保留一个聚合对象，给早期页面与联调脚本复用，避免一次性改完所有调用点。
 */
export const api = {
  dashboard: dashboard.overview,

  merchants: merchant.list,

  payments: payment.list,
  payment: payment.detail,
  capture: payment.capture,
  cancel: payment.cancel,
  refund: refund.apply,
  retry: payment.retry,
  resolveUnknown: payment.resolveUnknown,
  anomalies: payment.anomalies,

  refunds: refund.list,
  riskEvents: risk.events,
  riskSummary: risk.summary,
  notifyTasks: notify.tasks,
  retryNotifyTask: notify.retryTask,
  outboxEvents: notify.outbox,
  retryOutboxEvent: notify.retryOutbox,
  idemRecords: notify.idem,

  channels: channel.list,
  setChannelStatus: channel.setStatus,
  toggleCircuit: channel.toggleCircuit,

  quote: fx.quote,
  convert: fx.convert,

  settlements: settlement.list,
  settlementBatch: settlement.batch,
  runSettlement: settlement.run,
  settlementItems: settlement.items,
  settlementAdvance: settlement.advance,
  settlementPayables: settlement.payables,
  settlementStatements: settlement.statements,
  settlementStatementsPage: settlement.statementsPage,
  settlementPayouts: settlement.payouts,
  settlementPayoutsPage: settlement.payoutsPage,
  payout: settlement.payout,
  payoutOrders: settlement.payoutOrders,
  payoutOrderItems: settlement.payoutOrderItems,
  payoutApprovals: settlement.payoutApprovals,
  createPayoutOrder: settlement.createPayoutOrder,
  submitPayoutOrder: settlement.submitPayoutOrder,
  approvePayoutOrder: settlement.approvePayoutOrder,
  rejectPayoutOrder: settlement.rejectPayoutOrder,
  completePayoutOrder: settlement.completePayoutOrder,
  failPayoutOrder: settlement.failPayoutOrder,
  returnPayoutOrder: settlement.returnPayoutOrder,
  payoutFileUrl: settlement.payoutFileUrl,
  approvalTickets: approval.list,
  approvalWaitingCount: approval.waitingCount,
  approvalApprove: approval.approve,
  approvalReject: approval.reject,
  settlementSchedules: settlement.schedules,
  saveSettlementSchedule: settlement.saveSchedule,
  toggleSettlementSchedule: settlement.toggleSchedule,

  recon: recon.list,
  reconPage: recon.page,
  reconExceptionPage: recon.exceptionPage,
  runRecon: recon.run,
  reconExceptions: recon.exceptions,
  resolveRecon: recon.resolve,
  bankReconFetch: recon.bankFetch,
  bankReconFiles: recon.bankFiles,
  bankReconLines: recon.bankLines,
  bankReconDiffs: recon.bankDiffs,
  resolveBankReconDiff: recon.resolveBankDiff,
  reasonCodes: recon.reasonCodes,
  translateReason: recon.translateReason,

  disputes: dispute.list,
  openDispute: dispute.open,
  submitEvidence: dispute.evidence,
  resolveDispute: dispute.resolve,

  trialBalance: ledger.trialBalance,
  accounts: ledger.accounts,
  entries: ledger.entries,

  chaipay,
  mapflow
}

export default api
