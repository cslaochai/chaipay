const ZERO_DECIMALS = new Set(['JPY', 'KRW', 'IDR', 'VND'])
const THREE_DECIMALS = new Set(['KWD', 'BHD', 'JOD'])

export function decimals(currency) {
  if (!currency) return 2
  const c = currency.toUpperCase()
  if (ZERO_DECIMALS.has(c)) return 0
  if (THREE_DECIMALS.has(c)) return 3
  return 2
}

/** 最小单位 -> 展示字符串，例如 1999/USD -> "19.99 USD" */
export function money(minor, currency) {
  if (minor === null || minor === undefined) return '-'
  const d = decimals(currency)
  const n = Number(minor)
  const sign = n < 0 ? '-' : ''
  const abs = Math.abs(n)
  const scale = Math.pow(10, d)
  const whole = Math.floor(abs / scale)
  const frac = d === 0 ? '' : '.' + String(abs % scale).padStart(d, '0')
  return `${sign}${whole.toLocaleString('en-US')}${frac}${currency ? ' ' + currency : ''}`
}

/** 不带币种的金额，用于表格里已经标明币种的列 */
export function amount(minor, currency) {
  if (minor === null || minor === undefined) return '-'
  const d = decimals(currency)
  const n = Number(minor)
  const sign = n < 0 ? '-' : ''
  const abs = Math.abs(n)
  const scale = Math.pow(10, d)
  const whole = Math.floor(abs / scale)
  const frac = d === 0 ? '' : '.' + String(abs % scale).padStart(d, '0')
  return `${sign}${whole.toLocaleString('en-US')}${frac}`
}

export function bps(value) {
  return `${Number(value)} bps`
}

export function percent(value) {
  return `${(Number(value) * 100).toFixed(2)}%`
}

export function time(value) {
  if (!value) return '-'
  return String(value).replace('T', ' ').slice(0, 19)
}

export const STATUS = {
  CREATED: { text: '已创建', type: 'info' },
  AUTHORIZING: { text: '授权中', type: 'warning' },
  AUTHORIZED: { text: '已授权', type: 'warning' },
  CAPTURED: { text: '已请款', type: 'success' },
  PARTIALLY_REFUNDED: { text: '部分退款', type: 'warning' },
  REFUNDED: { text: '已退款', type: 'info' },
  VOIDED: { text: '已撤销', type: 'info' },
  FAILED: { text: '失败', type: 'danger' },
  SUCCEEDED: { text: '成功', type: 'success' },
  TIMEOUT_UNKNOWN: { text: '超时未知', type: 'danger' },
  PENDING_3DS: { text: '待 3DS', type: 'warning' },
  DECLINED: { text: '被拒', type: 'danger' },
  MATCHED: { text: '已匹配', type: 'success' },
  AMOUNT_MISMATCH: { text: '金额不符', type: 'danger' },
  MISSING_IN_CHANNEL: { text: '渠道缺单', type: 'warning' },
  MISSING_INTERNAL: { text: '内部缺单', type: 'warning' },
  RESOLVED: { text: '已处理', type: 'info' },
  CHARGEBACK_OPENED: { text: '拒付开案', type: 'danger' },
  EVIDENCE_SUBMITTED: { text: '已举证', type: 'warning' },
  WON: { text: '商户胜诉', type: 'success' },
  LOST: { text: '商户败诉', type: 'danger' },
  ACCEPTED: { text: '已认赔', type: 'info' },
  PAID: { text: '已打款', type: 'success' },
  PENDING: { text: '待处理', type: 'warning' },
  SETTLED: { text: '已结算', type: 'success' },
  ACTIVE: { text: '启用', type: 'success' },
  DOWN: { text: '停用', type: 'info' },
  SUCCESS: { text: '成功', type: 'success' },
  CLOSED: { text: '已关闭', type: 'info' },
  APPLIED: { text: '已受理', type: 'warning' },
  PROCESSING: { text: '处理中', type: 'warning' },
  FROZEN: { text: '已冻结', type: 'danger' },
  // chaipay 交易状态用的是网关协议里的原词，不另造一套中文码
  WAIT_BUYER_PAY: { text: '等待买家付款', type: 'warning' },
  TRADE_SUCCESS: { text: '交易成功', type: 'success' },
  TRADE_CLOSED: { text: '交易关闭', type: 'info' },
  TRADE_FINISHED: { text: '交易完结', type: 'info' }
}

export function statusText(s) {
  return STATUS[s]?.text || s || '-'
}

export function statusType(s) {
  return STATUS[s]?.type || 'info'
}
