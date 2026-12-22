<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import paymentApi from '@/api/payment'
import refundApi from '@/api/refund'
import api from '@/api'
import { hasPerm } from '@/lib/auth'
import {
  amount, decimals, statusText, statusType, time, channelName, currencyText,
  accountName, accountHint, bizTypeText, reasonText, orderText, refText
} from '@/lib/format'

/**
 * 交易详情弹框：正文只放明细，脚部收口所有动作。
 * 关联单据（清算批次 / 对账 / 拒付 / 退款）走二级弹框，不再 router.push 把整页切走。
 */
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  intentNo: { type: String, default: '' },
  title: { type: String, default: '交易详情' },
  width: { type: String, default: '900px' }
})

const emit = defineEmits(['update:modelValue', 'changed'])

const open = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const loading = ref(false)
const busy = ref(false)
const detail = ref(null)
const entries = ref([])

const sub = reactive({ open: false, kind: '', title: '', loading: false, rows: [] })

const settledBatchNo = computed(() => {
  const attempts = detail.value?.attempts || []
  return attempts.find(a => a.settlementBatchNo)?.settlementBatchNo || ''
})

const intent = computed(() => detail.value?.intent || null)

/**
 * 账务分录走的是账本口径（ledger:view），交易运营、商户运营这类岗位没有这个权限。
 * 分录拉不到不影响详情本身：没权限就不请求、不渲染那一块，而不是让整张单打不开。
 */
const canSeeLedger = computed(() => hasPerm('ledger:view'))
/** 脚部的关联单据同理，按各自模块的查询权限出现，避免点开一个 403 */
const canSeeBatch = computed(() => hasPerm('settlement:view'))
const canSeeRecon = computed(() => hasPerm('recon:view'))
const canSeeDispute = computed(() => hasPerm('dispute:view'))
const canSeeRefund = computed(() => hasPerm('refund:view'))
/** 代客退款：客服与运营才有这个按钮，财务与平台管理员都没有 */
const canRefund = computed(() => hasPerm('refund:create'))

/**
 * 可退余额 = 交易金额 - 已退 - 待复核。
 * 待复核的退款单已经占了额度，不扣掉会让同一笔交易被退成两倍。
 */
const refundableMinor = computed(() => {
  const it = intent.value
  if (!it) return 0
  const pending = (detail.value?.refunds || [])
    .filter(r => r.status === 'CREATED')
    .reduce((sum, r) => sum + Number(r.amountMinor || 0), 0)
  return Math.max(0, Number(it.amountMinor || 0) - Number(it.refundedAmountMinor || 0) - pending)
})

const refundDlg = reactive({ open: false, submitting: false, amount: '', reason: '', ticketNo: '' })

function openRefund() {
  const it = intent.value
  if (!it) return
  refundDlg.amount = amount(refundableMinor.value, it.currency).replace(/,/g, '')
  refundDlg.reason = ''
  refundDlg.ticketNo = ''
  refundDlg.open = true
}

async function submitRefund() {
  const it = intent.value
  if (!it) return
  if (!refundDlg.ticketNo.trim()) {
    ElMessage.warning('请填写关联的客服工单号')
    return
  }
  if (!refundDlg.reason.trim()) {
    ElMessage.warning('请填写退款原因')
    return
  }
  const minor = Math.round(Number(refundDlg.amount) * Math.pow(10, decimals(it.currency)))
  if (!minor || minor <= 0 || minor > refundableMinor.value) {
    ElMessage.warning('退款金额需大于 0 且不超过可退余额')
    return
  }
  refundDlg.submitting = true
  try {
    const res = await refundApi.apply({
      intentNo: it.intentNo,
      amountMinor: minor,
      reason: refundDlg.reason.trim(),
      ticketNo: refundDlg.ticketNo.trim()
    })
    ElMessage.success(res?.message || '退款已提交')
    refundDlg.open = false
    await load()
    emit('changed', it.intentNo)
  } catch (e) {
    // 拦截器已提示
  } finally {
    refundDlg.submitting = false
  }
}

function timelineType(s) {
  if (s === 'SUCCEEDED') return 'success'
  if (s === 'FAILED' || s === 'DECLINED') return 'danger'
  if (s === 'TIMEOUT_UNKNOWN' || s === 'PENDING_3DS') return 'warning'
  return 'primary'
}

async function load() {
  if (!props.intentNo) return
  loading.value = true
  detail.value = null
  entries.value = []
  try {
    detail.value = await paymentApi.detail(props.intentNo)
    if (canSeeLedger.value) {
      entries.value = (await api.entries({ refNo: props.intentNo })) || []
    }
  } finally {
    loading.value = false
  }
}

async function act(kind) {
  const it = intent.value
  if (!it) return
  busy.value = true
  try {
    if (kind === 'capture') await paymentApi.capture(it.intentNo)
    if (kind === 'cancel') await paymentApi.cancel(it.intentNo)
    if (kind === 'retry') await paymentApi.retry(it.intentNo, 'SUCCESS_RATE_FIRST')
    if (kind === 'resolve') await paymentApi.resolveUnknown(it.intentNo)
    await load()
    emit('changed', it.intentNo)
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

/** 关联单据二级弹框：同一张单的退款、拒付、对账、清算批次，就地看，不切页面 */
async function openSub(kind) {
  const it = intent.value
  if (!it) return
  sub.kind = kind
  sub.open = true
  sub.loading = true
  sub.rows = []
  sub.title = { batch: '清算批次明细', recon: '对账记录', dispute: '拒付与争议', refund: '退款记录' }[kind]
  try {
    if (kind === 'batch') {
      if (!settledBatchNo.value) return
      sub.title = `清算批次 ${settledBatchNo.value}`
      sub.rows = await api.settlementItems(settledBatchNo.value)
    }
    if (kind === 'recon') {
      sub.rows = (await api.recon()).filter(r => r.intentNo === it.intentNo)
    }
    if (kind === 'dispute') {
      sub.rows = (await api.disputes()).filter(d => d.intentNo === it.intentNo)
    }
    if (kind === 'refund') {
      sub.rows = await refundApi.list({ intentNo: it.intentNo })
    }
  } finally {
    sub.loading = false
  }
}

watch(
  () => [props.modelValue, props.intentNo],
  ([visible]) => {
    if (visible) load()
  },
  { immediate: true }
)
</script>

<template>
  <el-dialog v-model="open" :title="title" :width="width" top="6vh" destroy-on-close class="detail-dialog">
    <div v-if="loading" style="padding: 20px"><el-skeleton :rows="8" animated /></div>
    <div v-else-if="detail" class="drawer-body">
      <div class="drawer-head">
        <div>
          <div class="drawer-title">订单 {{ intent.orderNo || '-' }}</div>
          <div class="drawer-sub">
            <span>{{ intent.merchantName }}</span>
            <span class="muted">· 平台单号 {{ intent.intentNo }}</span>
          </div>
        </div>
        <el-tag :type="statusType(intent.status)" effect="dark">{{ statusText(intent.status) }}</el-tag>
      </div>

      <div class="panel flat">
        <div class="kv">
          <dt>交易金额</dt><dd class="num">{{ amount(intent.amountMinor, intent.currency) }}<span class="unit">{{ currencyText(intent.currency) }}</span></dd>
          <dt>结算金额</dt><dd class="num">{{ amount(intent.settleAmountMinor, intent.settleCurrency) }}<span class="unit">{{ currencyText(intent.settleCurrency) }}</span></dd>
          <dt>锁汇单号</dt><dd>{{ intent.fxQuoteNo ? refText(intent.fxQuoteNo) : '同币种，无需换汇' }}</dd>
          <dt>汇率</dt><dd>{{ intent.fxRate || '-' }}</dd>
          <dt>平台手续费</dt><dd class="num">{{ amount(intent.platformFeeMinor, intent.settleCurrency) }}<span class="unit">{{ currencyText(intent.settleCurrency) }}</span></dd>
          <dt>渠道成本</dt><dd class="num">{{ amount(intent.channelCostMinor, intent.settleCurrency) }}<span class="unit">{{ currencyText(intent.settleCurrency) }}</span></dd>
          <dt>商户实收</dt><dd class="num">
            {{ amount(intent.settleAmountMinor - intent.feeMinor, intent.settleCurrency) }}<span class="unit">{{ currencyText(intent.settleCurrency) }}</span>
          </dd>
          <dt>风控</dt><dd>{{ statusText(intent.riskDecision) }} · {{ intent.riskReason || '无拦截' }}</dd>
          <template v-if="intent.refundedAmountMinor > 0">
            <dt>退款金额</dt>
            <dd class="num">{{ amount(intent.refundedAmountMinor, intent.currency) }}<span class="unit">{{ currencyText(intent.currency) }}</span></dd>
          </template>
        </div>
      </div>

      <div class="panel flat" style="margin-top: 12px">
        <div class="panel-title"><h3>通道尝试记录</h3></div>
        <el-timeline>
          <el-timeline-item v-for="a in detail.attempts" :key="a.attemptNo" :type="timelineType(a.status)"
            :timestamp="time(a.createdAt)">
            <div class="tl-row">
              <strong>{{ channelName(a.channelCode) }}</strong>
              <el-tag size="small" :type="statusType(a.status)">{{ statusText(a.status) }}</el-tag>
              <span v-if="a.declineCode" class="muted">拒付码 {{ a.declineCode }}</span>
              <span class="muted">{{ a.latencyMs }}ms</span>
            </div>
            <div class="timeline-note">{{ reasonText(a.routeReason) }}</div>
            <div v-if="a.channelRef" class="timeline-note">
              渠道流水号 {{ refText(a.channelRef) }} · 手续费 {{ amount(a.feeMinor, a.currency) }} {{ currencyText(a.currency) }}
            </div>
          </el-timeline-item>
        </el-timeline>
      </div>

      <div v-if="canSeeLedger" class="panel flat" style="margin-top: 12px">
        <div class="panel-title"><h3>账务分录</h3></div>
        <el-table :data="entries" size="small">
          <el-table-column label="科目" min-width="200">
            <template #default="{ row }">
              <div>{{ accountName(row.accountNo) }}</div>
              <div class="no sub">{{ accountHint(row.accountNo) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="方向" width="70">
            <template #default="{ row }">
              <el-tag size="small" :type="row.direction === 'DEBIT' ? 'warning' : 'success'">
                {{ row.direction === 'DEBIT' ? '借' : '贷' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="金额" width="160" align="right">
            <template #default="{ row }">
              <span class="num">{{ amount(row.amountMinor, row.currency) }}</span>
              <span class="unit">{{ currencyText(row.currency) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="摘要" min-width="120">
            <template #default="{ row }">{{ bizTypeText(row.bizType) }}</template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <template #footer>
      <div class="dlg-footer">
        <div class="dlg-footer-main">
          <el-button v-if="canSeeBatch" size="small" :disabled="!settledBatchNo" @click="openSub('batch')">清算批次</el-button>
          <el-button v-if="canSeeRecon" size="small" @click="openSub('recon')">对账记录</el-button>
          <el-button v-if="canSeeDispute" size="small" @click="openSub('dispute')">拒付争议</el-button>
          <el-button v-if="canSeeRefund" size="small" @click="openSub('refund')">退款记录</el-button>
        </div>
        <div class="dlg-footer-side">
          <el-button v-if="intent && intent.status === 'AUTHORIZED'" v-perm="'payment:operate'" type="primary" size="small"
            :loading="busy" @click="act('capture')">确认收款</el-button>
          <el-button v-if="intent && (intent.status === 'CREATED' || intent.status === 'AUTHORIZING')"
            v-perm="'payment:operate'" size="small" :loading="busy" @click="act('cancel')">撤销</el-button>
          <el-button v-if="intent && intent.status === 'AUTHORIZING'" v-perm="'payment:operate'" type="warning" size="small"
            :loading="busy" @click="act('resolve')">查证未知结果</el-button>
          <el-button v-if="intent && intent.status === 'FAILED'" v-perm="'payment:retry'" type="primary" size="small"
            :loading="busy" @click="act('retry')">换道重试</el-button>
          <el-button v-if="intent && canRefund && refundableMinor > 0
              && (intent.status === 'CAPTURED' || intent.status === 'PARTIALLY_REFUNDED')"
            v-perm="'refund:create'" type="warning" size="small" @click="openRefund">代客退款</el-button>
          <el-button size="small" @click="open = false">关闭</el-button>
        </div>
      </div>
    </template>

    <el-dialog v-model="sub.open" :title="sub.title" width="820px" top="12vh" append-to-body>
      <el-table v-if="sub.kind === 'batch'" v-loading="sub.loading" :data="sub.rows" size="small" stripe max-height="420">
        <el-table-column label="支付单号" min-width="210">
          <template #default="{ row }">
            <span class="font-mono">{{ row.intentNo }}</span>
          </template>
        </el-table-column>
        <el-table-column label="交易额" width="140" align="right">
          <template #default="{ row }"><span class="num">{{ amount(row.grossMinor, intent.settleCurrency) }}</span></template>
        </el-table-column>
        <el-table-column label="渠道成本" width="130" align="right">
          <template #default="{ row }"><span class="num muted">{{ amount(row.channelCostMinor, intent.settleCurrency) }}</span></template>
        </el-table-column>
        <el-table-column label="净额" width="130" align="right">
          <template #default="{ row }"><span class="num strong">{{ amount(row.netMinor, intent.settleCurrency) }}</span></template>
        </el-table-column>
      </el-table>

      <el-table v-else-if="sub.kind === 'recon'" v-loading="sub.loading" :data="sub.rows" size="small" stripe max-height="420">
        <el-table-column prop="reconId" label="对账ID" min-width="180" />
        <el-table-column prop="reconDate" label="对账日" width="110" />
        <el-table-column label="渠道" width="150">
          <template #default="{ row }">{{ channelName(row.channelCode) }}</template>
        </el-table-column>
        <el-table-column label="内部/渠道" width="190" align="right">
          <template #default="{ row }">
            <span class="num">{{ amount(row.internalAmountMinor, row.currency) }} / {{ amount(row.channelAmountMinor, row.currency) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
      </el-table>

      <el-table v-else-if="sub.kind === 'dispute'" v-loading="sub.loading" :data="sub.rows" size="small" stripe max-height="420">
        <el-table-column prop="disputeNo" label="争议号" min-width="180" />
        <el-table-column prop="reasonCode" label="原因码" width="90" />
        <el-table-column label="金额" width="140" align="right">
          <template #default="{ row }"><span class="num">{{ amount(row.amountMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="发起时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
      </el-table>

      <el-table v-else v-loading="sub.loading" :data="sub.rows" size="small" stripe max-height="420">
        <el-table-column prop="refundNo" label="退款单号" min-width="190" />
        <el-table-column label="金额" width="140" align="right">
          <template #default="{ row }"><span class="num">{{ amount(row.amountMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="客服工单" min-width="160">
          <template #default="{ row }">
            <span v-if="row.ticketNo" class="font-mono">{{ row.ticketNo }}</span>
            <span v-else class="muted">商户发起</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">
              {{ row.status === 'CREATED' ? '待审批' : statusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="原因" min-width="150" show-overflow-tooltip />
        <el-table-column label="发起时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!sub.loading && !sub.rows.length" description="没有关联单据" :image-size="72" />
      <template #footer>
        <el-button size="small" @click="sub.open = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="refundDlg.open" title="代客退款" width="520px" top="10vh" append-to-body>
      <el-form label-width="96px" size="small">
        <el-form-item label="原交易">
          <span class="font-mono">{{ intent?.intentNo }}</span>
        </el-form-item>
        <el-form-item label="可退余额">
          <span class="num strong">{{ amount(refundableMinor, intent?.currency) }}</span>
          <span class="unit">{{ currencyText(intent?.currency) }}</span>
        </el-form-item>
        <el-form-item label="退款金额">
          <el-input v-model="refundDlg.amount" type="number" min="0.01">
            <template #append>{{ intent?.currency }}</template>
          </el-input>
        </el-form-item>
        <el-form-item label="客服工单号">
          <el-input v-model="refundDlg.ticketNo" placeholder="退款的依据，填客服工单号" maxlength="40" />
        </el-form-item>
        <el-form-item label="退款原因">
          <el-input v-model="refundDlg.reason" placeholder="如 未发货、客户取消" maxlength="120" />
        </el-form-item>
      </el-form>
      <div class="refund-note">
        退款从该商户待结算余额扣回；超过复核线的单子转资金复核，复核通过后出账。
      </div>
      <template #footer>
        <el-button size="small" @click="refundDlg.open = false">取消</el-button>
        <el-button size="small" type="primary" :loading="refundDlg.submitting" @click="submitRefund">确认退款</el-button>
      </template>
    </el-dialog>
  </el-dialog>
</template>

<style scoped>
.drawer-body {
  padding: 0 0 4px;
}

.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 4px 0 14px;
}

.drawer-title {
  font-size: 18px;
  font-weight: 700;
  font-family: 'SF Mono', Consolas, monospace;
}

.drawer-sub {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  word-break: break-all;
  margin-top: 2px;
  font-size: 12px;
}

.panel.flat {
  box-shadow: none;
  background: #fbfcfe;
}

.unit {
  margin-left: 4px;
  font-size: 12px;
  color: var(--muted);
}

.no.sub {
  margin-top: 2px;
  font-size: 11px;
  font-weight: 400;
  color: #9bb0c2;
}

/* 单号完整展示，不截断 */
:deep(.el-table .cell) {
  white-space: normal;
  word-break: break-all;
}

.tl-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 2px;
}

/* 脚部：左边是关联单据（读），右边是主操作 + 关闭 */
.dlg-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.dlg-footer-main,
.dlg-footer-side {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.dlg-footer-main {
  min-width: 0;
}

.refund-note {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--muted);
}
</style>