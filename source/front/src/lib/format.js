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

/** 币种中文名：表格里先用中文，代码只是括号里的补充 */
export const CURRENCY_NAME = {
  CNY: '人民币', USD: '美元', EUR: '欧元', GBP: '英镑', HKD: '港币', JPY: '日元',
  SGD: '新加坡元', THB: '泰铢', MYR: '林吉特', IDR: '印尼盾', AUD: '澳元', CAD: '加元', KRW: '韩元',
  PHP: '菲律宾比索', VND: '越南盾', AED: '阿联酋迪拉姆', BRL: '巴西雷亚尔',
  INR: '印度卢比', MXN: '墨西哥比索', ZAR: '南非兰特', TRY: '土耳其里拉', SEK: '瑞典克朗',
  PLN: '波兰兹罗提', DKK: '丹麦克朗', NOK: '挪威克朗', CHF: '瑞士法郎', SAR: '沙特里亚尔', TWD: '新台币'
}

export function currencyText(code) {
  if (!code) return '-'
  const c = String(code).toUpperCase()
  return CURRENCY_NAME[c] || c
}

/** 带代码的完整写法，例如 "美元 USD"，用在需要精确对齐的地方 */
export function currencyFull(code) {
  if (!code) return '-'
  const c = String(code).toUpperCase()
  return CURRENCY_NAME[c] ? `${CURRENCY_NAME[c]} ${c}` : c
}

/** 国家/地区中文名 */
export const COUNTRY_NAME = {
  CN: '中国', US: '美国', GB: '英国', DE: '德国', FR: '法国', NL: '荷兰', ES: '西班牙',
  IT: '意大利', HK: '中国香港', TW: '中国台湾', SG: '新加坡', MY: '马来西亚', TH: '泰国',
  ID: '印度尼西亚', PH: '菲律宾', JP: '日本', KR: '韩国', AU: '澳大利亚', CA: '加拿大',
  VN: '越南', IN: '印度', AE: '阿联酋', BR: '巴西', PT: '葡萄牙', BE: '比利时', AT: '奥地利',
  IE: '爱尔兰', FI: '芬兰', GR: '希腊', ZA: '南非', TR: '土耳其', SE: '瑞典', PL: '波兰',
  DK: '丹麦', NO: '挪威', CH: '瑞士', SA: '沙特阿拉伯', MX: '墨西哥'
}

export function countryText(code) {
  if (!code) return '-'
  const c = String(code).toUpperCase()
  return COUNTRY_NAME[c] || c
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
  CAPTURED: { text: '已收款', type: 'success' },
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
  // 清算批次中间态：确认净额 → 银行入账 → 平台记账
  CONFIRMED: { text: '净额已确认', type: 'warning' },
  BANK_CREDITED: { text: '银行已入账', type: 'warning' },
  CALCULATED: { text: '待提交', type: 'warning' },
  SUBMITTED: { text: '已提交银行', type: 'warning' },
  RETURNED: { text: '银行退票', type: 'danger' },
  PENDING: { text: '待处理', type: 'warning' },
  APPROVED: { text: '已通过', type: 'success' },
  REJECTED: { text: '已驳回', type: 'danger' },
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
  // 结算暂扣与报表实例
  HOLDING: { text: '在扣', type: 'warning' },
  RELEASED: { text: '已释放', type: 'info' },
  GENERATING: { text: '生成中', type: 'warning' },
  READY: { text: '可下载', type: 'success' },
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
  TRADE_FINISHED: { text: '交易完结', type: 'info' },
  // 产品侧预下单等待买家付款、以及撤销/失效一类终态
  PENDING_PAY: { text: '待买家付款', type: 'warning' },
  CANCELED: { text: '已撤销', type: 'info' },
  CANCELLED: { text: '已作废', type: 'info' },
  PENDING_APPROVAL: { text: '待审批', type: 'warning' },
  LOCKED: { text: '已锁定', type: 'info' },
  DISABLED: { text: '已停用', type: 'info' },
  EXPIRED: { text: '已失效', type: 'info' },
  USED: { text: '已使用', type: 'info' },
  WARNING: { text: '预警', type: 'warning' },
  CORRECTED: { text: '已更正', type: 'warning' },
  REVERSED: { text: '已冲正', type: 'warning' },
  NORMAL: { text: '正常', type: 'success' }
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

export function riskType(v) {
  if (v === 'LOW') return 'success'
  if (v === 'HIGH') return 'danger'
  return 'primary'
}

/** 行业类别（MCC）：只翻常见码，未收录的直接回显原码，不编造 */
export const MCC_NAME = {
  4111: '交通客运',
  4121: '出租车/网约车',
  4214: '货运物流',
  4722: '旅行社',
  4814: '电信服务',
  5045: '计算机与软件',
  5065: '电子零件',
  5085: '工业耗材',
  5311: '百货商店',
  5411: '超市与食品',
  5651: '服装成衣',
  5661: '鞋类零售',
  5691: '服饰买手店',
  5712: '家具家居',
  5722: '家用电器',
  5732: '消费电子',
  5734: '软件与数字商品',
  5812: '餐饮服务',
  5814: '快餐',
  5815: '数字媒体',
  5912: '药店',
  5941: '体育户外',
  5942: '图书文具',
  5944: '珠宝钟表',
  5977: '美妆护肤',
  5992: '花卉礼品',
  5995: '宠物用品',
  5999: '综合零售',
  7011: '酒店住宿',
  7230: '美容美发',
  7311: '广告服务',
  7372: '软件开发',
  7995: '博彩与游戏',
  7997: '健身与俱乐部',
  8011: '诊所与医疗',
  8062: '医院',
  8299: '教育培训',
  8999: '专业服务'
}

export function mccText(code) {
  if (!code) return '-'
  return MCC_NAME[code] || String(code)
}

/** 通道中文名：库里存的是英文机构名，界面按通道编码翻，未知编码按机构名反查，最后才回退原值 */
export const CHANNEL_NAME = {
  CH_US_CARD: '美国卡收单',
  CH_EU_CARD: '欧洲卡收单',
  CH_SEA_WALLET: '东南亚本地钱包',
  CH_SEPA_RAIL: 'SEPA 欧元区银行通道',
  CH_STRIPE: 'Stripe 卡收单',
  CH_CHAIPAY: '财付宝钱包',
  CH_JP_CARD: '日本卡收单',
  CH_KR_CARD: '韩国卡收单',
  CH_APAC_CARD: '亚太卡收单',
  CH_CN_UNIONPAY: '银联境内收单',
  CH_LATAM_CARD: '拉美卡收单',
  CH_AMER_CARD: '北美卡收单',
  CH_UK_FASTER: '英国快速支付通道',
  CH_EU_LOCAL: '欧洲本地银行通道',
  CH_MEA_CARD: '中东非洲卡收单',
  CHAIBANK_CN: '财银行境内卡收单',
  CHAIBANK_OS: '财银行境外卡收单'
}

/**
 * 机构英文名 -> 中文：通道表里的 name 存的是英文，编码又可能没收录，
 * 这里按名字再兜一层，避免页面上冒出半截英文。
 */
export const CHANNEL_ALIAS = {
  'US Card Acquiring': '美国卡收单',
  'EU Card Acquiring': '欧洲卡收单',
  'SEA Local Wallet': '东南亚本地钱包',
  'SEPA Bank Rail': 'SEPA 欧元区银行通道',
  'Stripe (adapter reserved)': 'Stripe 卡收单',
  'chaipay Wallet': '财付宝钱包',
  'JP Card Acquiring': '日本卡收单',
  'KR Card Acquiring': '韩国卡收单',
  'APAC Card Acquiring': '亚太卡收单',
  'UnionPay Domestic Acquiring': '银联境内收单',
  'LATAM Card Acquiring': '拉美卡收单',
  'CA Card Acquiring': '北美卡收单',
  'UK Faster Payments Rail': '英国快速支付通道',
  'EU Local Bank Rail': '欧洲本地银行通道',
  'MEA Card Acquiring': '中东非洲卡收单'
}

export function channelName(code, fallback) {
  if (code && CHANNEL_NAME[code]) return CHANNEL_NAME[code]
  if (fallback && CHANNEL_ALIAS[fallback]) return CHANNEL_ALIAS[fallback]
  return fallback || code || '-'
}

/** 只有机构名、没有编码时的翻译（链路 extra、账本科目名里都是这种情况） */
export function channelNameText(name) {
  if (!name) return '-'
  return CHANNEL_ALIAS[name] || name
}

/** 通道类型：CARD_ACQUIRER / LOCAL_WALLET / BANK_RAIL */
export const CHANNEL_TYPE = { CARD_ACQUIRER: '卡收单', LOCAL_WALLET: '本地钱包', BANK_RAIL: '银行通道' }

export function channelType(v) {
  return CHANNEL_TYPE[v] || v || '-'
}

/** 逗号/斜杠分隔的代码列表（币种、国家）：逐项翻中文，未收录的回退原码 */
export function codeList(text, fn) {
  if (!text) return '-'
  return String(text)
    .split(/[,，/、\s]+/)
    .filter(Boolean)
    .map(fn || (x => x))
    .join('、')
}

/** 充值渠道：BANK_SIM / CARD_SIM / ADMIN */
export const RECHARGE_CHANNEL = { BANK_SIM: '银行转账', CARD_SIM: '快捷支付', ADMIN: '运营补单' }

export function rechargeChannelText(v) {
  return RECHARGE_CHANNEL[v] || v || '-'
}

/**
 * 商户订单号：早期仿真灌进来的 SIMPAY+长数字、以及页面手工建单的 WEB-时间戳，
 * 展示层统一折算成「SO+日期-序号」，跟真实商户单号一个样子。
 * 库里存的原值不动，对账仍按原单号匹配。
 */
export function orderText(no) {
  const s = String(no || '')
  if (!s) return '-'
  let m = /^SIMPAY(\d{6})(\d{3,})$/.exec(s)
  if (m) return `SO${m[1]}-${m[2].slice(-5)}`
  m = /^WEB-(\d{10,})$/.exec(s)
  if (m) {
    const d = new Date(Number(m[1]))
    const p = n => String(n).padStart(2, '0')
    return `SO${String(d.getFullYear()).slice(2)}${p(d.getMonth() + 1)}${p(d.getDate())}-${String(Number(m[1]) % 10000).padStart(4, '0')}`
  }
  return s
}

/** 各类外部流水号（锁汇单、通道流水）：保留前缀 + 尾号，中段都是系统流水，不必全露 */
export function refText(no) {
  const s = String(no || '')
  if (!s) return '-'
  const m = /^([A-Za-z]{2,5})[_-]?(\d{6,})$/.exec(s)
  if (m) return `${m[1].toUpperCase()}…${m[2].slice(-8)}`
  return s
}

/**
 * 平台流水号：形如 PAY20261210153012345，中段是毫秒时间戳，整串排下来太长。
 * 列表里只留前缀 + 后 6 位，完整号挂在 title / 详情里。
 */
export function intentTail(no) {
  const s = String(no || '')
  if (!s) return '-'
  const m = /^([A-Za-z]{2,4})(\d{10,})$/.exec(s)
  if (m) return `${m[1].toUpperCase()}…${m[2].slice(-6)}`
  return s.length > 12 ? `${s.slice(0, 4)}…${s.slice(-6)}` : s
}

/** 账本科目名：兼容早期库里写死的科目名，展示时统一成中性叫法 */
export function accountLabel(name) {
  if (!name) return '-'
  return String(name).replace('备付金-模拟银行', '备付金-银行')
}

/**
 * 分录的科目编码翻译成中文科目。
 * 编码形如 A-RECV:CH_US_CARD:USD、L-PAYABLE:MERUS0001:USD，界面只出中文，编码留给对账用。
 */
export function accountName(accountNo) {
  if (!accountNo) return '-'
  const [head, mid] = String(accountNo).split(':')
  switch (head) {
    case 'A-RECV': return mid ? `渠道应收（${channelName(mid)}）` : '渠道应收'
    case 'L-CHANNEL-FEE': return '应付渠道费'
    case 'L-PAYABLE': return '商户待结算'
    case 'R-FEE': return '平台手续费收入'
    case 'ASSET': return '备付金-银行'
    case 'LIAB': return '商户待清算'
    case 'REVENUE': return '手续费收入'
    default: return head
  }
}

/** 科目的一句话说明：界面上不放编码，只告诉人这笔钱在这本账里代表什么 */
export function accountHint(accountNo) {
  if (!accountNo) return ''
  const head = String(accountNo).split(':')[0]
  switch (head) {
    case 'A-RECV': return '通道侧已收，尚未划回备付金'
    case 'L-CHANNEL-FEE': return '按笔计提，月结付给通道'
    case 'L-PAYABLE': return '待清算给商户的款项'
    case 'R-FEE': return '平台留存的手续费收入'
    case 'ASSET': return '银行备付金账户'
    case 'LIAB': return '商户待清算余额'
    case 'REVENUE': return '手续费收入'
    default: return ''
  }
}

/** 分录业务类型 */
export const BIZ_TYPE = {
  CAPTURE: '收款入账', REFUND: '退款出账', SETTLE: '清算出账',
  FEE: '费用计提', RECHARGE: '账户充值', WITHDRAW: '账户提现', ADJUST: '调账'
}

export function bizTypeText(v) {
  return BIZ_TYPE[v] || v || '-'
}

/** 路由策略 */
export const STRATEGY = {
  BALANCED: '均衡', COST_FIRST: '成本优先', SUCCESS_RATE_FIRST: '成功率优先', PRIORITY_FIRST: '优先级优先'
}

/** 结算暂扣类型 */
export const HOLD_TYPE = { RISK: '风控冻结', DISPUTE: '拒付冻结', RESERVE: '滚动保证金', MANUAL: '人工留存' }

export function holdTypeText(v) {
  return HOLD_TYPE[v] || v || '-'
}

/** 风控规则分组 */
export const RISK_RULE_GROUP = {
  FRAUD: '欺诈', AML: '反洗钱', CREDIT: '信用', LIMIT: '限额', LIST: '名单'
}

export function riskRuleGroupText(v) {
  return RISK_RULE_GROUP[v] || v || '-'
}

/** 风控命中动作 */
export const RISK_ACTION = {
  PASS: '放行', REVIEW: '人工复核', REJECT: '拒绝', CHALLENGE_3DS: '强制 3DS'
}

export function riskActionText(v) {
  return RISK_ACTION[v] || v || '-'
}

export function riskActionType(v) {
  if (v === 'PASS') return 'success'
  if (v === 'REJECT') return 'danger'
  return 'warning'
}

/** 报表分类 */
export const REPORT_CATEGORY = {
  TRADE: '交易', SETTLE: '结算', FEE: '手续费', RISK: '风控', COMPLIANCE: '合规'
}

export function reportCategoryText(v) {
  return REPORT_CATEGORY[v] || v || '-'
}

/** 审计模块：后端按接口路径推导，这里只做中文对照 */
export const AUDIT_MODULE = {
  MERCHANT: '商户', SETTLEMENT: '结算', PAYMENT: '交易', REFUND: '退款',
  RISK: '风控', REPORT: '报表', DISPUTE: '拒付', ACCOUNT: '账户',
  CHANNEL: '通道', FX: '汇率', RECON: '对账', NOTIFY: '通知',
  SYSTEM: '系统', CHAIPAY: '财付宝', LEDGER: '账本', ANOMALY: '异常', TICKET: '工单'
}

export function auditModuleText(v) {
  return AUDIT_MODULE[v] || v || '-'
}

/** 审计动作 */
export const AUDIT_ACTION = {
  CREATE: '新增', UPDATE: '修改', DELETE: '删除', RUN: '跑批', ACCRUE: '计提',
  RELEASE: '释放', RELEASE_DUE: '到期释放', TOGGLE: '启停', APPROVE: '通过', REJECT: '驳回',
  SUBMIT: '提交', CLOSE: '关闭', RETRY: '重试', COMPLETE: '完成',
  CANCEL: '撤销', CONFIRM: '确认', CONFIRM_3DS: '3DS 确认', HANDLE: '处理',
  FREEZE: '冻结', UNFREEZE: '解冻', PAYOUT: '打款', GENERATE: '生成', ROTATE: '轮换',
  RESOLVE: '差错处理', RESOLVE_UNKNOWN: '未知态查证', TEST: '试算', SYNC: '同步',
  CAPTURE: '请款', REFUND: '退款', PAY: '支付', DEBIT: '扣款',
  FAIL: '置失败', RETURN: '退票', SETTLE: '结算', PROCESSING: '受理出款',
  ACCEPT: '受理争议', EVIDENCE: '举证', RESERVE: '留存', CIRCUIT: '熔断',
  PRECREATE: '代客下单', RESET_PASSWORD: '重置密码', CHANGE_PASSWORD: '修改密码',
  RATE_CHANGE: '费率变更', STATUS: '状态变更', QUOTE: '报价', SCHEDULE: '排期', GRANT: '授权'
}

export function auditActionText(v) {
  return AUDIT_ACTION[v] || v || '-'
}

export function auditActionType(v) {
  if (v === 'RUN' || v === 'PAYOUT' || v === 'RELEASE' || v === 'RELEASE_DUE'
    || v === 'APPROVE' || v === 'CAPTURE' || v === 'SETTLE' || v === 'RESERVE') return 'success'
  if (v === 'DELETE' || v === 'REJECT' || v === 'FREEZE' || v === 'FAIL'
    || v === 'DEBIT' || v === 'RESET_PASSWORD' || v === 'CIRCUIT') return 'danger'
  if (v === 'UPDATE' || v === 'TOGGLE' || v === 'RETURN' || v === 'REFUND' || v === 'STATUS') return 'warning'
  return 'info'
}

/** 进件申请类型 */
export const APPLY_TYPE = { NEW: '新进件', UPGRADE: '升级', CHANGE: '变更', RE_KYC: '复审' }

export function applyTypeText(v) {
  return APPLY_TYPE[v] || v || '-'
}

/** 进件主体类型 */
export const SUBJECT_TYPE = { ENTERPRISE: '企业', INDIVIDUAL: '个体工商户', PERSON: '个人' }

export function subjectTypeText(v) {
  return SUBJECT_TYPE[v] || v || '-'
}

/** 进件状态 */
export const APPLY_STATUS = {
  DRAFT: '草稿', SUBMITTED: '待审核', REVIEWING: '审核中', SUPPLEMENT: '待补件',
  CHANNEL_PENDING: '通道审核中', APPROVED: '已通过', REJECTED: '已驳回'
}

export function applyStatusText(v) {
  return APPLY_STATUS[v] || v || '-'
}

export function applyStatusType(v) {
  if (v === 'APPROVED') return 'success'
  if (v === 'REJECTED') return 'danger'
  if (v === 'SUPPLEMENT') return 'warning'
  if (v === 'DRAFT') return 'info'
  return 'primary'
}

/** 审核结论 */
export const AUDIT_RESULT = { PASS: '通过', REJECT: '驳回', RETURN: '退回补件' }

export function auditResultText(v) {
  return AUDIT_RESULT[v] || v || '-'
}

/** 工单状态 */
export const TICKET_STATUS = { OPEN: '待受理', PROCESSING: '处理中', RESOLVED: '已解决', CLOSED: '已归档' }

export function ticketStatusText(v) {
  return TICKET_STATUS[v] || v || '-'
}

export function ticketStatusType(v) {
  if (v === 'RESOLVED') return 'success'
  if (v === 'CLOSED') return 'info'
  if (v === 'PROCESSING') return 'warning'
  return 'danger'
}

/** 工单分类 */
export const TICKET_CATEGORY = { SETTLE: '结算', TRADE: '交易', TECH: '技术', COMPLIANCE: '合规' }

export function ticketCategoryText(v) {
  return TICKET_CATEGORY[v] || v || '-'
}

/** 工单优先级 */
export const TICKET_PRIORITY = { P1: '紧急', P2: '较高', P3: '一般' }

export function ticketPriorityText(v) {
  return TICKET_PRIORITY[v] || v || '-'
}

export function ticketPriorityType(v) {
  if (v === 'P1') return 'danger'
  if (v === 'P2') return 'warning'
  return 'info'
}

export function strategyText(v) {
  return STRATEGY[v] || v || '-'
}

/** 路由说明是后端拼的字符串，里面还夹着策略枚举和 bps，界面统一换成中文 */
export function reasonText(v) {
  if (!v) return '-'
  let s = String(v)
  Object.entries(STRATEGY).forEach(([k, t]) => { s = s.split(k).join(t) })
  return s.replace(/(\d+(?:\.\d+)?)\s*bps/g, '$1 个基点')
}

// ---------------------------------------------------------------- 交易链路

/** 支付方式：CARD / WALLET / BANK_TRANSFER / CHAIPAY */
export const PAYMENT_METHOD = {
  CARD: '银行卡', WALLET: '电子钱包', BANK_TRANSFER: '银行转账', CHAIPAY: '财付宝钱包'
}

export function paymentMethodText(v) {
  return PAYMENT_METHOD[v] || v || '-'
}

/** 换汇成交类型：结汇 / 售汇 / 平台买入 / 平台卖出 */
export const FX_DEAL_TYPE = { SETTLE: '结汇', SALE: '售汇', BUY: '平台买入', SELL: '平台卖出' }

export function fxDealTypeText(v) {
  return FX_DEAL_TYPE[v] || v || '-'
}

/** 涉外申报方式：平台代申报 / 商户自行申报 */
export const DECLARE_TYPE = { AGENT: '平台代申报', SELF: '商户自行申报' }

export function declareTypeText(v) {
  return DECLARE_TYPE[v] || v || '-'
}

/** 商户回调事件类型：事件名是网关协议原词，界面只出中文含义 */
export const NOTIFY_EVENT = {
  'payment.pending': '支付待处理',
  'payment.captured': '收款成功',
  'payment.failed': '支付失败',
  'payment.canceled': '支付撤销',
  'payment.unknown': '状态未知',
  'payment.3ds_required': '需 3DS 验证',
  'refund.succeeded': '退款成功',
  'dispute.opened': '拒付开案',
  'settlement.paid': '结算已打款',
  'merchant.payout': '商户出款',
  'merchant.payout.submitted': '出款已提交',
  'merchant.payout.success': '出款成功',
  'merchant.payout.reversed': '出款冲正',
  'settlement.reserve.held': '保证金扣留',
  'settlement.reserve.released': '保证金释放'
}

export function notifyEventText(v) {
  return NOTIFY_EVENT[v] || v || '-'
}

/**
 * 链路各段自己的状态口径：同一串码在不同段落含义不同，
 * ACCEPTED 在申报段是「银行已受理」，在拒付段才是「已认赔」；
 * PENDING 在申报段是「待报送」，在通知段是「未送达」。
 * 所以按段落取中文，不能只查全局字典。
 */
export const TRACE_STAGE_STATUS = {
  RISK: {
    PASS: { text: '放行', type: 'success' },
    STEP_UP: { text: '升验', type: 'warning' },
    REJECT: { text: '拒绝', type: 'danger' }
  },
  FX: {
    ACTIVE: { text: '报价有效', type: 'warning' },
    USED: { text: '已成交', type: 'success' },
    EXPIRED: { text: '已失效', type: 'info' }
  },
  FX_DEAL: {
    PENDING: { text: '待交割', type: 'warning' },
    SUCCESS: { text: '已交割', type: 'success' },
    FAILED: { text: '交割失败', type: 'danger' },
    REVERSED: { text: '已冲正', type: 'warning' }
  },
  CHANNEL: {
    PENDING_PAY: { text: '待买家付款', type: 'warning' },
    PENDING_3DS: { text: '待 3DS 验证', type: 'warning' },
    SUCCEEDED: { text: '授权成功', type: 'success' },
    DECLINED: { text: '被拒', type: 'danger' },
    TIMEOUT_UNKNOWN: { text: '超时未知', type: 'danger' },
    ERROR: { text: '异常', type: 'danger' }
  },
  DECLARATION: {
    PENDING: { text: '待报送', type: 'warning' },
    SUBMITTED: { text: '已报送', type: 'warning' },
    ACCEPTED: { text: '银行已受理', type: 'success' },
    REJECTED: { text: '被退回', type: 'danger' },
    CORRECTED: { text: '已更正', type: 'warning' }
  },
  SETTLEMENT: {
    CREATED: { text: '已生成', type: 'warning' },
    CONFIRMED: { text: '净额已确认', type: 'warning' },
    BANK_CREDITED: { text: '银行已入账', type: 'warning' },
    PAID: { text: '已记账', type: 'success' },
    FAILED: { text: '记账失败', type: 'danger' }
  },
  PAYOUT: {
    CALCULATED: { text: '待提交', type: 'warning' },
    PENDING_APPROVAL: { text: '待审批', type: 'warning' },
    APPROVED: { text: '已审批', type: 'warning' },
    SUBMITTED: { text: '已提交银行', type: 'warning' },
    SUCCESS: { text: '已到账', type: 'success' },
    PAID: { text: '已到账', type: 'success' },
    FAILED: { text: '出款失败', type: 'danger' },
    RETURNED: { text: '银行退票', type: 'danger' },
    REJECTED: { text: '已驳回', type: 'danger' }
  },
  NOTIFY: {
    PENDING: { text: '未送达', type: 'warning' },
    SENT: { text: '已送达', type: 'success' },
    FAILED: { text: '送达失败', type: 'danger' }
  }
}

export function traceStatusText(stage, status) {
  return TRACE_STAGE_STATUS[stage]?.[status]?.text || statusText(status)
}

export function traceStatusType(stage, status) {
  const hit = TRACE_STAGE_STATUS[stage]?.[status]
  if (hit) return hit.type
  const s = String(status || '')
  if (/(FAIL|REJECT|DECLIN|RETURN|ERROR|VOID)/.test(s)) return 'danger'
  if (/(PENDING|CREATED|AUTHORIZ|WAIT|UNKNOWN|PROCESS|ACTIVE|USED)/.test(s)) return 'warning'
  return 'success'
}

/**
 * 耗时：时间轴上说明「这一段等了多久」。
 * 秒级以内给毫秒，一分钟以内给秒，再长给分时，跨天给天。
 */
export function durationText(ms) {
  if (ms === null || ms === undefined || ms === '') return '-'
  const n = Number(ms)
  if (!Number.isFinite(n) || n < 0) return '-'
  if (n < 1000) return `${n} 毫秒`
  if (n < 60000) return `${(n / 1000).toFixed(2).replace(/\.?0+$/, '')} 秒`
  const total = Math.round(n / 1000)
  const d = Math.floor(total / 86400)
  const h = Math.floor((total % 86400) / 3600)
  const m = Math.floor((total % 3600) / 60)
  const s = total % 60
  if (d > 0) return `${d} 天 ${h} 小时`
  if (h > 0) return `${h} 小时 ${m} 分`
  return `${m} 分 ${s} 秒`
}

/**
 * 链路节点 extra 字段名 -> 中文标签。
 * 后端把散落在各段的明细以 key-value 透到前端，这里统一翻成中文；
 * 未收录的新字段兜底回显原 key，不编造译名。
 */
export const TRACE_EXTRA_LABEL = {
  intentNo: '支付单号', orderNo: '商户订单号', merchantNo: '商户编号', country: '国家/地区',
  paymentMethod: '支付方式', cardBin: '卡号 BIN',
  decision: '风控结论',
  quoteNo: '报价单号', midRate: '中间价', clientRate: '客户成交价', spreadBps: '点差（基点）',
  expiresAt: '报价过期时间', lockedRate: '锁定汇率',
  dealNo: '成交单号', dealType: '成交类型', base: '基准币种', quote: '报价币种', rate: '成交汇率',
  converted: '换算金额', valueDate: '起息日', voucherNo: '记账凭证号', bankRef: '银行参考号',
  attemptNo: '通道尝试号', channelCode: '通道编码', channelName: '通道名称', channelRef: '通道流水号',
  declineCode: '拒付码', latencyMs: '耗时（毫秒）', routeReason: '路由理由',
  settleCurrency: '结算币种', settleAmount: '结算金额', fee: '商户手续费', channelCost: '通道成本',
  platformFee: '平台净收入',
  declarationNo: '申报单号', tradeCode: '交易编码', usdAmount: '折美元金额', declareType: '申报方式',
  batchNo: '清算批次号', settleDate: '清算日期', itemCount: '笔数', gross: '毛额', net: '净额',
  payoutNo: '打款单号', settleAccountNo: '结算账号', bankReceiptNo: '银行回执号', failReason: '失败原因',
  eventId: '事件 ID', eventType: '事件类型', retryCount: '重试次数'
}

export function traceExtraLabel(k) {
  return TRACE_EXTRA_LABEL[k] || k
}

/** 按字段名翻译取值：代码类字段复用既有字典，纯数字字段补上单位，其余原样回显 */
export function traceExtraValue(k, v) {
  if (v === null || v === undefined || v === '') return '-'
  switch (k) {
    case 'country': return countryText(v)
    case 'paymentMethod': return paymentMethodText(v)
    case 'channelCode': return channelName(v)
    case 'channelName': return channelNameText(v)
    case 'decision': return statusText(v)
    case 'dealType': return fxDealTypeText(v)
    case 'base':
    case 'quote':
    case 'settleCurrency': return currencyText(v)
    case 'declareType': return declareTypeText(v)
    case 'eventType': return notifyEventText(v)
    case 'spreadBps': return `${v} 个基点`
    case 'latencyMs': return `${v} 毫秒`
    case 'routeReason': return reasonText(v)
    default: return v
  }
}

/**
 * 后端链路详情句是拼好的整句，里面还嵌着国家码、支付方式码、币种对、成交类型、
 * 申报方式，以及通道机构的英文名。这里按固定写法逐类翻成中文；
 * 汇率对与代码只翻中文名、保留原码在括号里，对账时仍能对上。
 */
export function traceDetailText(text) {
  if (!text) return '-'
  let s = String(text)
  s = s.replace(/发生地\s*([A-Z]{2})\b/g, (_, c) => `发生地 ${countryText(c)}`)
  s = s.replace(/支付方式\s*([A-Z_]+)/g, (_, c) => `支付方式 ${paymentMethodText(c)}`)
  s = s.replace(/([A-Z]{3})→([A-Z]{3})/g, (_, a, b) => `${currencyText(a)}→${currencyText(b)}`)
  s = s.replace(/申报方式\s*([A-Z_]+)/g, (_, c) => `申报方式 ${declareTypeText(c)}`)
  s = s.replace(/风险等级\s*(LOW|NORMAL|HIGH)/g, (_, c) => `风险等级 ${riskText(c)}`)
  s = s.replace(/（(SETTLE|SALE|BUY|SELL)）/g, (_, c) => `（${fxDealTypeText(c)}）`)
  // 通道路由理由是后端拼的，里面带策略枚举与 bps，统一换成中文口径
  s = reasonText(s)
  // 通道机构名是英文，逐条换成中文；后面括号里的通道编码对运营没用，直接去掉
  Object.entries(CHANNEL_ALIAS).forEach(([en, cn]) => { s = s.split(en).join(cn) })
  s = s.replace(/（(?:CH|CHAIBANK|CSBANK)_[A-Z_]+）/g, '')
  return s
}
