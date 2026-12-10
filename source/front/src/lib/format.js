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
  SUSPENDED: { text: '已停用', type: 'info' },
  DOWN: { text: '停用', type: 'info' },
  SUCCESS: { text: '成功', type: 'success' },
  CLOSED: { text: '已关闭', type: 'info' },
  APPLIED: { text: '已受理', type: 'warning' },
  PROCESSING: { text: '处理中', type: 'warning' },
  FROZEN: { text: '已冻结', type: 'danger' },
  // 风控决策
  PASS: { text: '放行', type: 'success' },
  STEP_UP: { text: '升验', type: 'warning' },
  REJECT: { text: '拒绝', type: 'danger' },
  // 对账异常类型
  FEE_MISMATCH: { text: '费用不符', type: 'danger' },
  ERROR: { text: '异常', type: 'danger' },
  // 通知 / 幂等 / outbox
  IN_PROGRESS: { text: '处理中', type: 'warning' },
  COMPLETED: { text: '已完成', type: 'success' },
  SENT: { text: '已投递', type: 'success' },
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

/** 商户风险等级：库里存 LOW/NORMAL/HIGH，界面只出中文 */
export const RISK_LEVEL = { LOW: '低风险', NORMAL: '普通', HIGH: '高风险' }

export function riskText(v) {
  return RISK_LEVEL[v] || v || '-'
}

/** 通道中文名：库里存的是英文机构名，界面按通道编码翻，未知编码回退原名 */
export const CHANNEL_NAME = {
  CH_US_CARD: '美国卡收单',
  CH_EU_CARD: '欧洲卡收单',
  CH_SEA_WALLET: '东南亚本地钱包',
  CH_SEPA_RAIL: 'SEPA 欧元区银行通道',
  CH_STRIPE: 'Stripe 卡收单',
  CH_CHAIPAY: '财付宝钱包'
}

export function channelName(code, fallback) {
  return CHANNEL_NAME[code] || fallback || code || '-'
}

/** 通道类型：CARD_ACQUIRER / LOCAL_WALLET / BANK_RAIL */
export const CHANNEL_TYPE = { CARD_ACQUIRER: '卡收单', LOCAL_WALLET: '本地钱包', BANK_RAIL: '银行通道' }

export function channelType(v) {
  return CHANNEL_TYPE[v] || v || '-'
}

/** 充值渠道：BANK_SIM / CARD_SIM / ADMIN */
export const RECHARGE_CHANNEL = { BANK_SIM: '银行转账', CARD_SIM: '快捷支付', ADMIN: '运营补单' }

export function rechargeChannelText(v) {
  return RECHARGE_CHANNEL[v] || v || '-'
}

/** 账本科目名：兼容早期库里写死的科目名，展示时统一成中性叫法 */
export function accountLabel(name) {
  if (!name) return '-'
  return String(name).replace('备付金-模拟银行', '备付金-银行')
}
