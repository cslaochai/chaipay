<script setup>
import { ref, reactive, onMounted, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import api from '@/api'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { amount, money, decimals, statusText, statusType, time, percent } from '@/lib/format'

const route = useRoute()
const router = useRouter()

const list = ref([])
const merchants = ref([])
const loading = ref(false)
const filter = reactive({ merchantNo: '', status: '', limit: 200 })
const { page, size, total, rows } = usePager(list)

const drawer = reactive({ open: false, loading: false, detail: null, entries: [] })

const createDialog = reactive({ open: false, submitting: false })
const form = reactive({
  merchantNo: 'MERUS0001',
  orderNo: '',
  amount: 100,
  currency: 'USD',
  settleCurrency: 'USD',
  country: 'US',
  paymentMethod: 'CARD',
  strategy: 'BALANCED',
  autoCapture: true,
  autoRetry: true,
  idempotencyKey: ''
})

const statuses = ['CREATED', 'AUTHORIZING', 'AUTHORIZED', 'CAPTURED', 'PARTIALLY_REFUNDED', 'REFUNDED', 'FAILED', 'VOIDED']

async function load() {
  loading.value = true
  try {
    const params = { limit: filter.limit }
    if (filter.merchantNo) params.merchantNo = filter.merchantNo
    if (filter.status) params.status = filter.status
    list.value = await api.payments(params)
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  filter.merchantNo = ''
  filter.status = ''
  page.value = 1
  load()
}

async function openDetail(row) {
  drawer.open = true
  drawer.loading = true
  drawer.detail = null
  drawer.entries = []
  try {
    drawer.detail = await api.payment(row.intentNo)
    drawer.entries = await api.entries({ refNo: row.intentNo })
  } finally {
    drawer.loading = false
  }
}

const refundForm = reactive({ amount: 0, reason: '', working: false })

function prepareRefund() {
  const d = drawer.detail?.intent
  if (!d) return
  refundForm.amount = Number(amount(d.amountMinor - d.refundedAmountMinor, d.currency).replace(/,/g, ''))
  refundForm.reason = ''
}

async function doRefund() {
  const it = drawer.detail.intent
  refundForm.working = true
  try {
    const minor = Math.round(Number(refundForm.amount) * Math.pow(10, decimals(it.currency)))
    await api.refund(it.intentNo, { amountMinor: minor, reason: refundForm.reason || 'operator refund' })
    await openDetail({ intentNo: it.intentNo })
    await load()
  } finally {
    refundForm.working = false
  }
}

async function act(kind) {
  const it = drawer.detail.intent
  try {
    if (kind === 'capture') await api.capture(it.intentNo)
    if (kind === 'cancel') await api.cancel(it.intentNo)
    if (kind === 'retry') await api.retry(it.intentNo, 'SUCCESS_RATE_FIRST')
    if (kind === 'resolve') await api.resolveUnknown(it.intentNo)
    await openDetail({ intentNo: it.intentNo })
    await load()
  } catch (e) {
    // 拦截器已提示
  }
}

function openCreate() {
  form.orderNo = 'WEB-' + Date.now()
  form.idempotencyKey = 'web-' + Date.now()
  form.amount = 100
  createDialog.open = true
}

async function submitCreate() {
  createDialog.submitting = true
  try {
    const body = {
      merchantNo: form.merchantNo,
      orderNo: form.orderNo,
      amountMinor: Math.round(Number(form.amount) * Math.pow(10, decimals(form.currency))),
      currency: form.currency,
      settleCurrency: form.settleCurrency,
      country: form.country,
      paymentMethod: form.paymentMethod,
      strategy: form.strategy,
      autoCapture: form.autoCapture,
      autoRetry: form.autoRetry
    }
    const result = await api.createPayment(body, form.idempotencyKey || null)
    createDialog.open = false
    await load()
    await openDetail({ intentNo: result.intent.intentNo })
  } finally {
    createDialog.submitting = false
  }
}

function timelineType(s) {
  if (s === 'SUCCEEDED') return 'success'
  if (s === 'FAILED' || s === 'DECLINED') return 'danger'
  if (s === 'TIMEOUT_UNKNOWN' || s === 'PENDING_3DS') return 'warning'
  return 'primary'
}

onMounted(async () => {
  merchants.value = await api.merchants()
  if (route.query.merchantNo) filter.merchantNo = String(route.query.merchantNo)
  if (route.query.status) filter.status = String(route.query.status)
  await load()
  if (route.query.intentNo) {
    await openDetail({ intentNo: String(route.query.intentNo) })
  }
})

/** 该笔交易已清算时，attempt 上会带批次号，可直接跳到清算批次 */
const settledBatchNo = computed(() => {
  const attempts = drawer.detail?.attempts || []
  return attempts.find(a => a.settlementBatchNo)?.settlementBatchNo || ''
})

function goMerchant() {
  const it = drawer.detail?.intent
  if (!it) return
  router.push({ path: '/merchants', query: { merchantNo: it.merchantNo } })
}

function goBatch() {
  if (!settledBatchNo.value) return
  router.push({ path: '/settlement', query: { batchNo: settledBatchNo.value } })
}

function goRecon() {
  const it = drawer.detail?.intent
  if (!it) return
  router.push({ path: '/recon', query: { intentNo: it.intentNo } })
}

function goDisputes() {
  const it = drawer.detail?.intent
  if (!it) return
  router.push({ path: '/disputes', query: { intentNo: it.intentNo } })
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>交易</h2>
      </div>
      <div class="toolbar">
        <el-button @click="load">刷新</el-button>
        <el-button type="primary" @click="openCreate">新建支付</el-button>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="商户">
            <el-select v-model="filter.merchantNo" clearable placeholder="全部商户" style="width: 210px" @change="search">
              <el-option v-for="m in merchants" :key="m.merchantNo" :label="`${m.name} (${m.merchantNo})`" :value="m.merchantNo" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="filter.status" clearable placeholder="全部状态" style="width: 150px" @change="search">
              <el-option v-for="s in statuses" :key="s" :label="statusText(s)" :value="s" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="search">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
      </div>
    </el-card>

    <el-card class="table-card" shadow="never">
      <div class="card-head">
        <h3>交易流水</h3>
        <span class="hint">共 {{ total }} 笔</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe @row-click="openDetail">
        <el-table-column class-name="font-mono" prop="intentNo" label="平台单号" min-width="190" />
        <el-table-column prop="orderNo" label="订单号" min-width="170" show-overflow-tooltip />
        <el-table-column label="金额" width="150" align="right">
          <template #default="{ row }">
            <span class="num">{{ amount(row.amountMinor, row.currency) }} {{ row.currency }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结算" width="170" align="right">
          <template #default="{ row }">
            <span v-if="row.settleCurrency !== row.currency" class="num">
              {{ amount(row.settleAmountMinor, row.settleCurrency) }} {{ row.settleCurrency }}
            </span>
            <span v-else class="muted">同币种</span>
          </template>
        </el-table-column>
        <el-table-column label="汇率" width="100" align="right">
          <template #default="{ row }">
            <span class="num muted">{{ row.fxRate || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="channelCode" label="通道" width="130" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
      </el-table>
      <div class="list-footer">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :page-sizes="PAGE_SIZES"
          :total="total"
          background
          layout="total, sizes, prev, pager, next, jumper"
        />
      </div>
    </el-card>

    <el-drawer v-model="drawer.open" size="56%" :with-header="false">
      <div v-if="drawer.loading" style="padding: 20px"><el-skeleton :rows="8" animated /></div>
      <div v-else-if="drawer.detail" class="drawer-body">
        <div class="drawer-head">
          <div>
            <div class="drawer-title">{{ drawer.detail.intent.intentNo }}</div>
            <div class="muted">{{ drawer.detail.intent.merchantName }} · 订单 {{ drawer.detail.intent.orderNo }}</div>
          </div>
          <el-tag :type="statusType(drawer.detail.intent.status)" effect="dark">
            {{ statusText(drawer.detail.intent.status) }}
          </el-tag>
        </div>

        <div class="panel flat">
          <div class="kv">
            <dt>交易金额</dt><dd class="num">{{ money(drawer.detail.intent.amountMinor, drawer.detail.intent.currency) }}</dd>
            <dt>结算金额</dt><dd class="num">{{ money(drawer.detail.intent.settleAmountMinor, drawer.detail.intent.settleCurrency) }}</dd>
            <dt>锁汇单号</dt><dd>{{ drawer.detail.intent.fxQuoteNo || '同币种，无需换汇' }}</dd>
            <dt>汇率</dt><dd>{{ drawer.detail.intent.fxRate || '-' }}</dd>
            <dt>平台手续费</dt><dd class="num">{{ money(drawer.detail.intent.platformFeeMinor, drawer.detail.intent.settleCurrency) }}</dd>
            <dt>渠道成本</dt><dd class="num">{{ money(drawer.detail.intent.channelCostMinor, drawer.detail.intent.settleCurrency) }}</dd>
            <dt>商户实收</dt><dd class="num">
              {{ money(drawer.detail.intent.settleAmountMinor - drawer.detail.intent.feeMinor, drawer.detail.intent.settleCurrency) }}
            </dd>
            <dt>风控</dt><dd>{{ statusText(drawer.detail.intent.riskDecision) }} · {{ drawer.detail.intent.riskReason }}</dd>
            <dt>已退款</dt><dd class="num">{{ money(drawer.detail.intent.refundedAmountMinor, drawer.detail.intent.currency) }}</dd>
          </div>
        </div>

        <div class="panel flat" style="margin-top: 12px">
          <div class="panel-title"><h3>尝试记录 attempts</h3></div>
          <el-timeline>
            <el-timeline-item v-for="a in drawer.detail.attempts" :key="a.attemptNo" :type="timelineType(a.status)"
              :timestamp="time(a.createdAt)">
              <div class="tl-row">
                <strong>{{ a.channelCode }}</strong>
                <el-tag size="small" :type="statusType(a.status)">{{ statusText(a.status) }}</el-tag>
                <span v-if="a.declineCode" class="muted">decline {{ a.declineCode }}</span>
                <span class="muted">{{ a.latencyMs }}ms</span>
              </div>
              <div class="timeline-note">{{ a.routeReason }}</div>
              <div class="timeline-note" v-if="a.channelRef">渠道流水 {{ a.channelRef }} · 手续费 {{ amount(a.feeMinor, a.currency) }} {{ a.currency }}</div>
            </el-timeline-item>
          </el-timeline>
        </div>

        <div class="panel flat" style="margin-top: 12px">
          <div class="panel-title"><h3>账务分录</h3></div>
          <el-table :data="drawer.entries" size="small">
            <el-table-column prop="accountName" label="账户" min-width="180" />
            <el-table-column prop="direction" label="方向" width="70">
              <template #default="{ row }">
                <el-tag size="small" :type="row.direction === 'DEBIT' ? 'warning' : 'success'">
                  {{ row.direction === 'DEBIT' ? '借' : '贷' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="金额" width="150" align="right">
              <template #default="{ row }">
                <span class="num">{{ amount(row.amountMinor, row.currency) }} {{ row.currency }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="摘要" min-width="140" />
          </el-table>
        </div>

        <div class="panel flat" style="margin-top: 12px">
          <div class="panel-title"><h3>关联单据</h3></div>
          <div class="toolbar">
            <el-button size="small" @click="goMerchant">商户资料</el-button>
            <el-button size="small" :disabled="!settledBatchNo" @click="goBatch">
              清算批次{{ settledBatchNo ? ' ' + settledBatchNo : '' }}
            </el-button>
            <el-button size="small" @click="goRecon">对账记录</el-button>
            <el-button size="small" @click="goDisputes">拒付与争议</el-button>
          </div>
        </div>

        <div class="panel flat" style="margin-top: 12px">
          <div class="panel-title"><h3>操作</h3></div>
          <div class="toolbar">
            <el-button v-if="drawer.detail.intent.status === 'AUTHORIZED'" type="primary" size="small" @click="act('capture')">请款</el-button>
            <el-button v-if="drawer.detail.intent.status === 'CREATED' || drawer.detail.intent.status === 'AUTHORIZING'"
              size="small" @click="act('cancel')">撤销</el-button>
            <el-button v-if="drawer.detail.intent.status === 'FAILED'" size="small" @click="act('retry')">换通道重试</el-button>
            <el-button v-if="drawer.detail.intent.status === 'AUTHORIZING'" type="warning" size="small" @click="act('resolve')">
              查证未知结果
            </el-button>
            <el-divider direction="vertical" />
            <el-input-number v-model="refundForm.amount" :min="0.01" :step="0.01" size="small" style="width: 130px" />
            <el-input v-model="refundForm.reason" size="small" placeholder="退款原因" style="width: 180px" />
            <el-button size="small" :loading="refundForm.working" @click="prepareRefund">带出可退金额</el-button>
            <el-button type="danger" size="small" :loading="refundForm.working" @click="doRefund">退款</el-button>
          </div>
        </div>
      </div>
    </el-drawer>

    <el-dialog v-model="createDialog.open" title="新建支付" width="560px">
      <el-form label-width="110px">
        <el-form-item label="商户">
          <el-select v-model="form.merchantNo" style="width: 100%">
            <el-option v-for="m in merchants" :key="m.merchantNo" :label="`${m.name} (${m.merchantNo})`" :value="m.merchantNo" />
          </el-select>
        </el-form-item>
        <el-form-item label="订单号"><el-input v-model="form.orderNo" /></el-form-item>
        <el-form-item label="金额 / 币种">
          <div class="toolbar">
            <el-input-number v-model="form.amount" :min="0.01" :precision="2" :step="1" style="width: 160px" />
            <el-select v-model="form.currency" style="width: 110px">
              <el-option v-for="c in ['USD', 'EUR', 'GBP', 'HKD', 'SGD', 'CNY', 'THB', 'JPY', 'IDR', 'MYR']" :key="c" :label="c" :value="c" />
            </el-select>
            <span class="muted">结算币种</span>
            <el-select v-model="form.settleCurrency" style="width: 100px">
              <el-option v-for="c in ['USD', 'EUR', 'GBP', 'SGD', 'CNY', 'HKD']" :key="c" :label="c" :value="c" />
            </el-select>
          </div>
        </el-form-item>
        <el-form-item label="路由策略">
          <el-radio-group v-model="form.strategy">
            <el-radio-button value="BALANCED">均衡</el-radio-button>
            <el-radio-button value="COST_FIRST">成本优先</el-radio-button>
            <el-radio-button value="SUCCESS_RATE_FIRST">成功率优先</el-radio-button>
            <el-radio-button value="PRIORITY_FIRST">优先级优先</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="幂等键">
          <el-input v-model="form.idempotencyKey" placeholder="留空则按订单号幂等" />
        </el-form-item>
        <el-form-item label="自动请款">
          <el-switch v-model="form.autoCapture" />
          <span class="muted" style="margin-left: 12px">重试</span>
          <el-switch v-model="form.autoRetry" style="margin-left: 8px" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="createDialog.submitting" @click="submitCreate">下单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.drawer-body {
  padding: 4px 24px 32px;
}

.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 0 14px;
}

.drawer-title {
  font-size: 18px;
  font-weight: 700;
  font-family: 'SF Mono', Consolas, monospace;
}

.panel.flat {
  box-shadow: none;
  background: #fbfcfe;
}

.tl-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 2px;
}
</style>

