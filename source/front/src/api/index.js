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

/**
 * 汇总出口。页面按需引用具体域模块（import paymentApi from '@/api/payment'），
 * 这里保留一个聚合对象，给早期页面与演示脚本复用，避免一次性改完所有调用点。
 */
export const api = {
  dashboard: dashboard.overview,

  merchants: merchant.list,

  payments: payment.list,
  payment: payment.detail,
  createPayment: payment.create,
  capture: payment.capture,
  cancel: payment.cancel,
  refund: payment.refund,
  retry: payment.retry,
  resolveUnknown: payment.resolveUnknown,

  channels: channel.list,
  setChannelStatus: channel.setStatus,
  toggleCircuit: channel.toggleCircuit,

  quote: fx.quote,
  convert: fx.convert,

  settlements: settlement.list,
  runSettlement: settlement.run,
  settlementItems: settlement.items,

  recon: recon.list,
  runRecon: recon.run,
  reconExceptions: recon.exceptions,
  resolveRecon: recon.resolve,

  disputes: dispute.list,
  openDispute: dispute.open,
  submitEvidence: dispute.evidence,
  resolveDispute: dispute.resolve,

  trialBalance: ledger.trialBalance,
  accounts: ledger.accounts,
  entries: ledger.entries,

  chaipay,

  simulate: (count) => request.post('/simulation/traffic', { count })
}

export default api
