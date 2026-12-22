<script setup>
import { ref, reactive, onMounted, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import api from '@/api'
import DetailDialog from '@/components/DetailDialog.vue'
import { DEFAULT_PAGE_SIZE } from '@/lib/pagination'
import { amount, money, statusText, statusType, time, currencyText, currencyFull, channelName } from '@/lib/format'

const route = useRoute()
const router = useRouter()

/** 岗位工作台入口（/review/payouts）在路由 meta 上锁一个页签；业务岗仍进默认全量页签 */
const lockedTab = route.meta?.tab || ''
const pageTitle = computed(() => route.meta?.title || '清算与结算')
const tab = ref(lockedTab || 'batches')
const loading = ref(false)
const running = ref(false)

const batches = ref([])
const payables = ref([])
const statements = ref([])
const payouts = ref([])
const payoutOrders = ref([])
const scheduleRows = ref([])
const stmtMerchant = ref('')

/** 批次与待打款走服务端分页：三千多批、六千多户，整份下发没有意义 */
const batchPage = ref(1)
const batchSize = ref(DEFAULT_PAGE_SIZE)
const batchTotal = ref(0)
const payablePage = ref(1)
const payableSize = ref(DEFAULT_PAGE_SIZE)
const payableTotal = ref(0)
const payableKeyword = ref('')

const drawer = reactive({ open: false, loading: false, batch: null, items: [] })
const orderDrawer = reactive({ open: false, loading: false, order: null, items: [], approvals: [] })

/** 出款单自己的状态口径，比全局 STATUS 多说一层「待复核 / 已退回」 */
const PAYOUT_STATUS = {
  CALCULATED: { text: '待提交', type: 'warning' },
  PENDING_APPROVAL: { text: '待复核', type: 'primary' },
  SUBMITTED: { text: '已提交银行', type: 'warning' },
  SUCCESS: { text: '已到账', type: 'success' },
  FAILED: { text: '出款失败', type: 'danger' },
  RETURNED: { text: '银行退票', type: 'danger' },
  REJECTED: { text: '已退回', type: 'danger' }
}

function payoutStatusText(v) {
  return PAYOUT_STATUS[v]?.text || statusText(v)
}

function payoutStatusType(v) {
  return PAYOUT_STATUS[v]?.type || 'info'
}

/** 三段流程条：提交复核 → 复核 → 银行打款，当前停在哪一步一眼能看出来 */
const orderStep = computed(() => {
  const order = orderDrawer.order
  if (!order) return { active: 0, status: 'process', submitDesc: '', reviewDesc: '', payDesc: '' }
  const trail = orderDrawer.approvals || []
  const lastApply = [...trail].reverse().find(a => a.result === 'APPLY')
  const lastPass = [...trail].reverse().find(a => a.result === 'PASS')
  const lastReject = [...trail].reverse().find(a => a.result === 'REJECT')
  const submitDesc = lastApply ? `${lastApply.approver} · ${lastApply.approvedAt}` : '待财务发起'
  switch (order.status) {
    case 'PENDING_APPROVAL':
      return { active: 1, status: 'process', submitDesc, reviewDesc: '等待复核', payDesc: '复核通过后提交银行' }
    case 'REJECTED':
      return { active: 1, status: 'error', submitDesc, reviewDesc: lastReject ? `${lastReject.approver} 退回` : '已退回', payDesc: '未出款，改完可重新提交' }
    case 'SUBMITTED':
      return { active: 2, status: 'process', submitDesc, reviewDesc: lastPass ? `${lastPass.approver} 已通过` : '复核通过', payDesc: `回执 ${order.bankReceiptNo || '-'}` }
    case 'SUCCESS':
      return { active: 3, status: 'success', submitDesc, reviewDesc: lastPass ? `${lastPass.approver} 已通过` : '复核通过', payDesc: `到账 ${order.completedAt || order.submittedAt || ''}` }
    case 'FAILED':
    case 'RETURNED':
      return { active: 3, status: 'error', submitDesc, reviewDesc: lastPass ? `${lastPass.approver} 已通过` : '复核通过', payDesc: order.failReason || '银行退回' }
    default:
      return { active: 0, status: 'process', submitDesc: '待财务发起', reviewDesc: '提交后进入复核', payDesc: '复核通过后提交银行' }
  }
})

const scheduleDialog = reactive({
  open: false,
  submitting: false,
  form: { scheduleNo: '', scope: 'GLOBAL', scopeRef: '', cycleType: 'T0', cutoffTime: '23:59:59', minAmount: 0, currency: '*', holidayRule: 'NEXT' }
})

const detail = reactive({ open: false, title: '详情', subject: '', subtitle: '', status: null, fields: [] })

/** 结算政策里的枚举都存英文，界面统一出口中文 */
const SCOPE = { GLOBAL: '全局', MERCHANT: '按商户', CHANNEL: '按通道', CURRENCY: '按币种' }
const CYCLE = { T0: 'T+0 实时', T1: 'T+1', T3: 'T+3', WEEKLY: '周结', MONTHLY: '月结' }
const HOLIDAY = { NEXT: '顺延下一工作日', WORKDAY: '提前最近工作日', NONE: '不顺延' }

const scopeText = v => SCOPE[v] || v || '-'
const cycleText = v => CYCLE[v] || v || '-'
const holidayText = v => HOLIDAY[v] || v || '-'

function scopeRefText(scope, ref) {
  if (!ref) return ''
  if (scope === 'CURRENCY') return currencyText(ref)
  if (scope === 'CHANNEL') return channelName(ref)
  return ref
}

function showPayable(row) {
  detail.title = '待打款详情'
  detail.subject = row.merchantName || row.merchantNo
  detail.subtitle = `${row.merchantNo} · ${currencyFull(row.currency)}`
  detail.status = null
  detail.fields = [
    { label: '商户号', value: row.merchantNo },
    { label: '商户名称', value: row.merchantName },
    { label: '币种', value: currencyFull(row.currency) },
    { label: '可结算金额', value: money(row.payableMinor, row.currency), mono: true, strong: true },
    { label: '结算账户', value: row.accountNo }
  ]
  detail.open = true
}

function showPayout(row) {
  detail.title = '打款详情'
  detail.subject = row.payoutNo
  detail.subtitle = `${row.merchantNo} · ${currencyFull(row.currency)}`
  detail.status = { text: '已打款', type: 'success' }
  detail.fields = [
    { label: '打款单号', value: row.payoutNo, mono: true },
    { label: '商户号', value: row.merchantNo },
    { label: '币种', value: currencyFull(row.currency) },
    { label: '打款金额', value: money(row.amountMinor, row.currency), mono: true, strong: true },
    { label: '打款时间', value: time(row.createdAt) }
  ]
  detail.open = true
}

const statementState = reactive({ page: 1, size: 20, total: 0, rows: [] })
const payoutState = reactive({ page: 1, size: 20, total: 0, rows: [] })
const batchRows = computed(() => batches.value)
const payableRows = computed(() => payables.value)

async function loadBatches() {
  const res = await api.settlements({ pageNum: batchPage.value, pageSize: batchSize.value })
  batches.value = res.list || []
  batchTotal.value = Number(res.total || 0)
}

async function loadPayables() {
  const res = await api.settlementPayables({
    keyword: payableKeyword.value || undefined,
    pageNum: payablePage.value,
    pageSize: payableSize.value
  })
  payables.value = res.list || []
  payableTotal.value = Number(res.total || 0)
}

watch([batchPage, batchSize], loadBatches)
watch([payablePage, payableSize], loadPayables)

async function loadStatements() {
  const res = await api.settlementStatementsPage({
    keyword: stmtMerchant.value.trim() || undefined,
    pageNum: statementState.page,
    pageSize: statementState.size
  })
  statementState.rows = res.list || []
  statementState.total = Number(res.total || 0)
}

async function loadPayouts() {
  const res = await api.settlementPayoutsPage({
    pageNum: payoutState.page,
    pageSize: payoutState.size
  })
  payoutState.rows = res.list || []
  payoutState.total = Number(res.total || 0)
}

function searchStatements() {
  statementState.page = 1
  loadStatements()
}

function changeStatementPage(p) {
  statementState.page = p
  loadStatements()
}

function changeStatementSize(s) {
  statementState.size = s
  statementState.page = 1
  loadStatements()
}

function changePayoutPage(p) {
  payoutState.page = p
  loadPayouts()
}

function changePayoutSize(s) {
  payoutState.size = s
  payoutState.page = 1
  loadPayouts()
}

/** 待打款按关键字查：页码收回第一页，页码变化由 watch 触发加载 */
function searchPayables() {
  if (payablePage.value === 1) loadPayables()
  else payablePage.value = 1
}

async function loadPayoutOrders() {
  payoutOrders.value = await api.payoutOrders()
}

async function loadSchedules() {
  scheduleRows.value = await api.settlementSchedules()
}

async function load() {
  loading.value = true
  try {
    await Promise.all([loadBatches(), loadPayables(), loadStatements(), loadPayouts(),
      loadPayoutOrders(), loadSchedules()])
  } finally {
    loading.value = false
  }
}

async function run() {
  running.value = true
  try {
    const created = await api.runSettlement()
    ElMessage.success(`生成 ${created.length} 个清算批次`)
    batchPage.value = 1
    await load()
  } finally {
    running.value = false
  }
}

async function openBatch(batch) {
  drawer.open = true
  drawer.batch = batch
  drawer.items = []
  drawer.loading = true
  try {
    drawer.items = await api.settlementItems(batch.batchNo)
  } finally {
    drawer.loading = false
  }
}

/** 手动推进一步：银行抖动或记账失败时，运营不用等后台任务 */
async function advanceBatch(row) {
  try {
    const next = await api.settlementAdvance(row.batchNo)
    ElMessage.success(`已推进：${statusText(next.status)}`)
    await loadBatches()
  } catch (e) {
    ElMessage.error(e?.message || '推进失败')
  }
}

async function doPayout(row) {
  await ElMessageBox.confirm(
    `确认为「${row.merchantName || row.merchantNo}」生成出款单？金额 ${money(row.payableMinor, row.currency)}，生成后需提交银行才真正出款。`,
    '生成出款单',
    { type: 'warning', confirmButtonText: '生成出款单' }
  )
  const order = await api.createPayoutOrder(row.merchantNo, row.currency)
  ElMessage.success(`出款单 ${order.payoutNo} 已生成，净额 ${money(order.netMinor, order.currency)}，待提交银行`)
  tab.value = 'payout-orders'
  await load()
  await openOrder(order)
}

async function openOrder(order) {
  orderDrawer.open = true
  orderDrawer.order = order
  orderDrawer.items = []
  orderDrawer.approvals = []
  orderDrawer.loading = true
  try {
    const [items, approvals] = await Promise.all([
      api.payoutOrderItems(order.payoutNo),
      api.payoutApprovals(order.payoutNo)
    ])
    orderDrawer.items = items
    orderDrawer.approvals = approvals
  } finally {
    orderDrawer.loading = false
  }
}

/** 出款单弹框脚部的动作：先在弹框里把事办完，办完就地刷新，不用退出去找行 */
async function actOrder(kind) {
  const row = orderDrawer.order
  if (!row) return
  try {
    if (kind === 'submit') await submitOrder(row)
    if (kind === 'approve') await approveOrder(row)
    if (kind === 'reject') await rejectOrder(row)
    if (kind === 'complete') await completeOrder(row)
    if (kind === 'fail') await failOrder(row)
    if (kind === 'return') await returnOrder(row)
    if (kind === 'file') await exportOrder(row)
  } catch {
    // 取消确认框会走这里，不改状态
  }
  const fresh = payoutOrders.value.find(o => o.payoutNo === row.payoutNo)
  if (fresh) orderDrawer.order = fresh
  orderDrawer.approvals = await api.payoutApprovals(row.payoutNo).catch(() => [])
}

/** 提交复核：钱不动，只是把单子推到复核队列，所以确认文案不再提备付金 */
async function submitOrder(row) {
  const again = row.status === 'REJECTED'
  await ElMessageBox.confirm(
    again
      ? '该单已被复核退回，确认按原金额重新提交复核？'
      : `提交后进入复核队列，由资金复核岗确认通过才会记账出款（${money(row.netMinor, row.currency)}）。`,
    again ? '重新提交复核' : '提交复核',
    { type: 'warning', confirmButtonText: '提交复核' }
  )
  await api.submitPayoutOrder(row.payoutNo)
  ElMessage.success('已提交复核，等待资金复核岗处理')
  await load()
}

/** 复核通过：后端在这一步记账并把单子推给银行，提交人不能自己批 */
async function approveOrder(row) {
  const { value } = await ElMessageBox.prompt(
    `复核通过后立即记账，平台备付金减少 ${money(row.netMinor, row.currency)} 并提交银行。复核意见可留空。`,
    '复核通过',
    { confirmButtonText: '通过', cancelButtonText: '再看看', inputPlaceholder: '如 金额与结算批次核对一致' }
  )
  await api.approvePayoutOrder(row.payoutNo, value || '')
  ElMessage.success('复核通过，已提交银行')
  await load()
}

async function rejectOrder(row) {
  const { value } = await ElMessageBox.prompt('退回原因会展示给发起人，建议写清要改什么', '退回', {
    confirmButtonText: '退回',
    inputPlaceholder: '如 本期含拒付未扣，请重算后重报',
    inputValidator: v => (v && v.trim() ? true : '请填写退回原因')
  })
  await api.rejectPayoutOrder(row.payoutNo, value)
  ElMessage.success('已退回，金额未出款')
  await load()
}

async function completeOrder(row) {
  await api.completePayoutOrder(row.payoutNo)
  ElMessage.success('已登记到账回执')
  await load()
}

async function failOrder(row) {
  const { value } = await ElMessageBox.prompt('填写失败原因（银行退票码或说明）', '出款失败', {
    confirmButtonText: '确认失败',
    inputPlaceholder: '如 R01 账户不存在'
  })
  await api.failPayoutOrder(row.payoutNo, value || '')
  ElMessage.success('已置为失败，金额退回商户待结算')
  await load()
}

async function returnOrder(row) {
  const { value } = await ElMessageBox.prompt('填写退票原因', '银行退票', {
    confirmButtonText: '确认退票',
    inputPlaceholder: '如 R03 账号与户名不符'
  })
  await api.returnPayoutOrder(row.payoutNo, value || '')
  ElMessage.success('已登记退票，金额退回商户待结算')
  await load()
}

async function exportOrder(row) {
  const token = localStorage.getItem('chaipay.token') || ''
  const resp = await fetch(api.payoutFileUrl(row.payoutNo), {
    headers: token ? { Authorization: `Bearer ${token}` } : {}
  })
  if (!resp.ok) {
    ElMessage.error('结算文件下载失败')
    return
  }
  const blob = await resp.blob()
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${row.payoutNo}.csv`
  link.click()
  URL.revokeObjectURL(url)
}

function openSchedule(row) {
  scheduleDialog.form = row
    ? {
        scheduleNo: row.scheduleNo,
        scope: row.scope,
        scopeRef: row.scopeRef || '',
        cycleType: row.cycleType,
        cutoffTime: row.cutoffTime,
        minAmount: (row.minAmountMinor || 0) / 100,
        currency: row.currency,
        holidayRule: row.holidayRule
      }
    : { scheduleNo: '', scope: 'GLOBAL', scopeRef: '', cycleType: 'T0', cutoffTime: '23:59:59', minAmount: 0, currency: '*', holidayRule: 'NEXT' }
  scheduleDialog.open = true
}

async function submitSchedule() {
  scheduleDialog.submitting = true
  try {
    const f = scheduleDialog.form
    await api.saveSettlementSchedule({
      scheduleNo: f.scheduleNo || undefined,
      scope: f.scope,
      scopeRef: f.scopeRef || undefined,
      cycleType: f.cycleType,
      cutoffTime: f.cutoffTime,
      minAmountMinor: Math.round(Number(f.minAmount || 0) * 100),
      currency: f.currency || '*',
      holidayRule: f.holidayRule
    })
    scheduleDialog.open = false
    ElMessage.success('结算政策已保存，下一次跑批生效')
    await loadSchedules()
  } finally {
    scheduleDialog.submitting = false
  }
}

async function toggleSchedule(row) {
  await api.toggleSettlementSchedule(row.scheduleNo)
  ElMessage.success(row.status === 'ENABLED' ? '政策已停用' : '政策已启用')
  await loadSchedules()
}

function goMerchant(merchantNo) {
  router.push({ path: '/merchants', query: { merchantNo } })
}

async function openBatchByNo(batchNo) {
  const target = batches.value.find(b => b.batchNo === batchNo)
  if (target) {
    await openBatch(target)
    return
  }
  // 不在当前页就按批次号单独取，不能要求用户翻页找到它
  const one = await api.settlementBatch(batchNo)
  if (one) await openBatch(one)
}

/** 批次跑完后到保证金页按这批计提，链路继续往下走 */
function toReserve(batch) {
  router.push({ path: '/settlement/reserve', query: { batchNo: batch.batchNo } })
}

async function onTabChange() {
  if (tab.value === 'payables') await loadPayables()
  else if (tab.value === 'statements') await loadStatements()
  else if (tab.value === 'payouts') await loadPayouts()
  else if (tab.value === 'payout-orders') await loadPayoutOrders()
  else if (tab.value === 'schedules') await loadSchedules()
}

onMounted(async () => {
  await load()
  const batchNo = route.query.batchNo
  if (batchNo) await openBatchByNo(String(batchNo))
  if (route.query.tab) tab.value = String(route.query.tab)
})

/** 已在结算页时从顶部搜索跳到某个批次：只改 query 不会重新挂载组件，得跟着 query 走 */
watch(() => route.query.batchNo, async (no) => {
  if (no) await openBatchByNo(String(no))
})

/** 锁了页签的工作台只渲染本岗位那一块，避免复核岗看到跑批、结算政策这些不属于他的功能 */
function tabVisible(name) {
  return !lockedTab || lockedTab === name
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>{{ pageTitle }}</h2>
      </div>
      <div class="toolbar">
        <el-button v-perm="'settlement:run'" type="primary" :loading="running" @click="run">跑一次清算</el-button>
      </div>
    </div>

    <el-card class="table-card tabs-card" shadow="never">
      <el-tabs v-model="tab" @tab-change="onTabChange">
        <el-tab-pane v-if="tabVisible('batches')" :label="`清算批次（${batchTotal}）`" name="batches">
          <el-table v-loading="loading" :data="batchRows" size="small" stripe>
            <el-table-column class-name="font-mono no-cell" prop="batchNo" label="批次号" min-width="240" />
            <el-table-column label="渠道" min-width="150">
              <template #default="{ row }">{{ channelName(row.channelCode, row.channelName) }}</template>
            </el-table-column>
            <el-table-column prop="settleDate" label="结算日" width="110" />
            <el-table-column label="币种" width="90">
              <template #default="{ row }">
                <el-tooltip :content="row.currency" placement="top">
                  <span>{{ currencyText(row.currency) }}</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column label="交易总额" width="160" align="right">
              <template #default="{ row }"><span class="num">{{ amount(row.grossMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="渠道成本" width="140" align="right">
              <template #default="{ row }"><span class="num muted">{{ amount(row.channelCostMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="净额" width="160" align="right">
              <template #default="{ row }"><span class="num strong">{{ amount(row.netMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column align="center" prop="itemCount" label="笔数" width="80" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="生成时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
            <el-table-column label="银行入账" width="160">
              <template #default="{ row }">
                <span v-if="row.bankCreditedAt" class="muted">{{ time(row.bankCreditedAt) }}</span>
                <el-tooltip v-else :content="row.failReason || '等待银行入账'" placement="top">
                  <span class="muted">{{ row.status === 'PAID' ? '单账模式' : '待入账' }}</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="230">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openBatch(row)">详情</el-button>
                <el-button link type="primary" size="small" @click="toReserve(row)">计提保证金</el-button>
                <el-button v-if="row.status !== 'PAID'" link type="warning" size="small" @click="advanceBatch(row)">
                  推进
                </el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              v-model:current-page="batchPage"
              v-model:page-size="batchSize"
              :total="batchTotal"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane v-if="tabVisible('payables')" :label="`待打款（${payableTotal}）`" name="payables">
          <div class="pane-toolbar">
            <el-input
              v-model="payableKeyword"
              clearable
              placeholder="商户号或名称"
              style="width: 240px"
              @keyup.enter="searchPayables"
              @clear="searchPayables"
            />
            <el-button size="small" @click="searchPayables">查询</el-button>
          </div>
          <el-table v-loading="loading" :data="payableRows" size="small" stripe>
            <el-table-column label="商户" min-width="200">
              <template #default="{ row }">
                <el-button link type="primary" @click="goMerchant(row.merchantNo)">{{ row.merchantName || row.merchantNo }}</el-button>
                <div class="muted">{{ row.merchantNo }}</div>
              </template>
            </el-table-column>
            <el-table-column label="币种" width="90">
              <template #default="{ row }">
                <el-tooltip :content="row.currency" placement="top">
                  <span>{{ currencyText(row.currency) }}</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column label="可结算金额" width="170" align="right">
              <template #default="{ row }"><span class="num strong">{{ money(row.payableMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="账户" min-width="230">
              <template #default="{ row }"><span class="muted">{{ row.accountNo }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="150">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="showPayable(row)">详情</el-button>
                <el-button v-perm="'settlement:payout'" type="primary" link size="small" @click="doPayout(row)">打款</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              v-model:current-page="payablePage"
              v-model:page-size="payableSize"
              :total="payableTotal"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane v-if="tabVisible('statements')" :label="`结算单（${statementState.total}）`" name="statements">
          <div class="pane-toolbar">
            <el-input
              v-model="stmtMerchant"
              clearable
              placeholder="商户号或名称"
              style="width: 240px"
              @keyup.enter="searchStatements"
              @clear="searchStatements"
            />
            <el-button :loading="loading" @click="searchStatements">查询</el-button>
          </div>
          <el-table v-loading="loading" :data="statementState.rows" size="small" stripe>
            <el-table-column class-name="font-mono" prop="batchNo" label="批次号" min-width="220" />
            <el-table-column prop="settleDate" label="结算日" width="110" />
            <el-table-column label="商户" min-width="190">
              <template #default="{ row }">
                <el-button link type="primary" @click="goMerchant(row.merchantNo)">{{ row.merchantName || row.merchantNo }}</el-button>
              </template>
            </el-table-column>
            <el-table-column label="渠道" width="150">
              <template #default="{ row }">{{ channelName(row.channelCode, row.channelName) }}</template>
            </el-table-column>
            <el-table-column label="币种" width="90">
              <template #default="{ row }">
                <el-tooltip :content="row.currency" placement="top">
                  <span>{{ currencyText(row.currency) }}</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column label="交易总额" width="150" align="right">
              <template #default="{ row }"><span class="num">{{ amount(row.grossMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="渠道成本" width="140" align="right">
              <template #default="{ row }"><span class="num muted">{{ amount(row.channelCostMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="商户净收" width="150" align="right">
              <template #default="{ row }"><span class="num strong">{{ amount(row.netMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column align="center" prop="itemCount" label="笔数" width="80" />
            <el-table-column fixed="right" label="操作" width="80">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openBatchByNo(row.batchNo)">详情</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              :current-page="statementState.page"
              :page-size="statementState.size"
              :total="statementState.total"
              @current-change="changeStatementPage"
              @size-change="changeStatementSize"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane v-if="tabVisible('payout-orders')" :label="`出款单（${payoutOrders.length}）`" name="payout-orders">
          <el-table v-loading="loading" :data="payoutOrders" size="small" stripe>
            <el-table-column prop="payoutNo" label="出款单号" min-width="192" class-name="font-mono" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="payoutStatusType(row.status)" effect="plain" size="small">{{ payoutStatusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="商户" min-width="140">
              <template #default="{ row }">
                <el-button link type="primary" @click="goMerchant(row.merchantNo)">{{ row.merchantNo }}</el-button>
              </template>
            </el-table-column>
            <el-table-column label="结算周期" width="170">
              <template #default="{ row }"><span class="muted">{{ row.periodStart }} ~ {{ row.periodEnd }}</span></template>
            </el-table-column>
            <el-table-column label="净额" width="145" align="right">
              <template #default="{ row }"><span class="num strong">{{ money(row.netMinor, row.currency) }}</span></template>
            </el-table-column>
            
            <el-table-column label="银行回执" width="170">
              <template #default="{ row }"><span class="mono muted">{{ row.bankReceiptNo || '-' }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="240">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openOrder(row)">明细</el-button>
                <el-button
                  v-if="row.status === 'CALCULATED'"
                  v-perm="'settlement:payout'"
                  link
                  type="primary"
                  size="small"
                  @click="submitOrder(row)"
                >提交复核</el-button>
                <el-button
                  v-if="row.status === 'REJECTED'"
                  v-perm="'settlement:payout'"
                  link
                  type="primary"
                  size="small"
                  @click="submitOrder(row)"
                >重新提交</el-button>
                <el-button
                  v-if="row.status === 'PENDING_APPROVAL'"
                  v-perm="'settlement:approve'"
                  link
                  type="success"
                  size="small"
                  @click="approveOrder(row)"
                >复核通过</el-button>
                <el-button
                  v-if="row.status === 'PENDING_APPROVAL'"
                  v-perm="'settlement:return'"
                  link
                  type="danger"
                  size="small"
                  @click="rejectOrder(row)"
                >退回</el-button>
                <el-button
                  v-if="row.status === 'SUBMITTED'"
                  v-perm="'settlement:payout'"
                  link
                  type="success"
                  size="small"
                  @click="completeOrder(row)"
                >确认到账</el-button>
                <el-button
                  v-if="row.status === 'SUBMITTED'"
                  v-perm="'settlement:return'"
                  link
                  type="danger"
                  size="small"
                  @click="failOrder(row)"
                >失败</el-button>
                <el-button
                  v-if="row.status === 'SUBMITTED' || row.status === 'SUCCESS'"
                  v-perm="'settlement:return'"
                  link
                  type="warning"
                  size="small"
                  @click="returnOrder(row)"
                >退票</el-button>
                <el-button v-perm="'settlement:view'" link size="small" @click="exportOrder(row)">结算文件</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="tabVisible('schedules')" :label="`结算政策（${scheduleRows.length}）`" name="schedules">
          <div class="pane-toolbar">
            <el-button v-perm="'settlement:run'" size="small" type="primary" @click="openSchedule(null)">新增政策</el-button>
          </div>
          <el-table v-loading="loading" :data="scheduleRows" size="small" stripe>
            <el-table-column label="范围" width="150">
              <template #default="{ row }">
                {{ scopeText(row.scope) }}<span v-if="row.scopeRef" class="muted"> · {{ scopeRefText(row.scope, row.scopeRef) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="周期" width="110">
              <template #default="{ row }">{{ cycleText(row.cycleType) }}</template>
            </el-table-column>
            <el-table-column prop="cutoffTime" label="日切时点" width="120" />
            <el-table-column label="起打金额" width="140" align="right">
              <template #default="{ row }">{{ money(row.minAmountMinor, row.currency === '*' ? 'CNY' : row.currency) }}</template>
            </el-table-column>
            <el-table-column label="币种" width="90">
              <template #default="{ row }">{{ row.currency === '*' ? '全部币种' : currencyText(row.currency) }}</template>
            </el-table-column>
            <el-table-column label="节假日" width="150">
              <template #default="{ row }">{{ holidayText(row.holidayRule) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" effect="plain" size="small">
                  {{ row.status === 'ENABLED' ? '生效中' : '已停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="生效时间" width="170">
              <template #default="{ row }"><span class="muted">{{ time(row.effectiveFrom) }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="160">
              <template #default="{ row }">
                <el-button v-perm="'settlement:run'" link type="primary" size="small" @click="openSchedule(row)">编辑</el-button>
                <el-button v-perm="'settlement:run'" link type="danger" size="small" @click="toggleSchedule(row)">
                  {{ row.status === 'ENABLED' ? '停用' : '启用' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="tabVisible('payouts')" :label="`打款记录（${payoutState.total}）`" name="payouts">
          <el-table v-loading="loading" :data="payoutState.rows" size="small" stripe>
            <el-table-column class-name="font-mono" prop="payoutNo" label="打款单号" min-width="190" />
            <el-table-column label="商户" min-width="180">
              <template #default="{ row }">
                <el-button link type="primary" @click="goMerchant(row.merchantNo)">{{ row.merchantNo }}</el-button>
              </template>
            </el-table-column>
            <el-table-column label="币种" width="90">
              <template #default="{ row }">{{ currencyText(row.currency) }}</template>
            </el-table-column>
            <el-table-column label="打款金额" width="170" align="right">
              <template #default="{ row }"><span class="num strong">{{ money(row.amountMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="打款时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="80">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="showPayout(row)">详情</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              :current-page="payoutState.page"
              :page-size="payoutState.size"
              :total="payoutState.total"
              @current-change="changePayoutPage"
              @size-change="changePayoutSize"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="drawer.open" title="清算批次详情" width="860px" top="8vh" destroy-on-close>
      <div v-if="drawer.batch" class="drawer-body">
        <div class="drawer-head">
          <div>
            <div class="drawer-title">{{ drawer.batch.batchNo }}</div>
            <div class="muted">{{ channelName(drawer.batch.channelCode, drawer.batch.channelName) }} · {{ drawer.batch.settleDate }} · {{ currencyFull(drawer.batch.currency) }}</div>
          </div>
          <el-tag :type="statusType(drawer.batch.status)" effect="dark">{{ statusText(drawer.batch.status) }}</el-tag>
        </div>

        <div class="summary">
          <div>
            <div class="lbl">交易总额</div>
            <div class="val">{{ amount(drawer.batch.grossMinor, drawer.batch.currency) }}</div>
          </div>
          <div>
            <div class="lbl">渠道成本</div>
            <div class="val">{{ amount(drawer.batch.channelCostMinor, drawer.batch.currency) }}</div>
          </div>
          <div>
            <div class="lbl">打款净额</div>
            <div class="val accent">{{ amount(drawer.batch.netMinor, drawer.batch.currency) }}</div>
          </div>
        </div>

        <el-skeleton v-if="drawer.loading" :rows="5" animated />
        <el-table v-else :data="drawer.items" size="small">
          <el-table-column label="支付单号" min-width="200">
            <template #default="{ row }">
              <span class="font-mono">{{ row.intentNo }}</span>
            </template>
          </el-table-column>
          <el-table-column label="通道尝试号" min-width="200">
            <template #default="{ row }">
              <span class="font-mono">{{ row.attemptNo }}</span>
            </template>
          </el-table-column>
          <el-table-column label="交易额" width="140" align="right">
            <template #default="{ row }">
              <span class="num">{{ amount(row.grossMinor, drawer.batch.currency) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="渠道成本" width="120" align="right">
            <template #default="{ row }">
              <span class="num muted">{{ amount(row.channelCostMinor, drawer.batch.currency) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="净额" width="130" align="right">
            <template #default="{ row }">
              <span class="num strong">{{ amount(row.netMinor, drawer.batch.currency) }}</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <template #footer>
        <el-button size="small" @click="drawer.open = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="orderDrawer.open" title="出款单明细" width="900px" top="8vh" destroy-on-close>
      <div v-if="orderDrawer.order" class="drawer-body">
        <div class="drawer-head">
          <div>
            <div class="drawer-title">{{ orderDrawer.order.payoutNo }}</div>
            <div class="muted">
              {{ orderDrawer.order.merchantNo }} · {{ currencyFull(orderDrawer.order.currency) }} ·
              {{ orderDrawer.order.periodStart }} ~ {{ orderDrawer.order.periodEnd }}
            </div>
          </div>
          <el-tag :type="payoutStatusType(orderDrawer.order.status)" effect="dark">
            {{ payoutStatusText(orderDrawer.order.status) }}
          </el-tag>
        </div>

        <el-steps
          :active="orderStep.active"
          :process-status="orderStep.status"
          finish-status="success"
          align-center
          class="order-steps"
        >
          <el-step title="提交复核" :description="orderStep.submitDesc" />
          <el-step title="复核" :description="orderStep.reviewDesc" />
          <el-step title="银行打款" :description="orderStep.payDesc" />
        </el-steps>

        <div class="summary">
          <div>
            <div class="lbl">交易总额</div>
            <div class="val">{{ amount(orderDrawer.order.grossMinor, orderDrawer.order.currency) }}</div>
          </div>
          <div>
            <div class="lbl">渠道费</div>
            <div class="val">{{ amount(-orderDrawer.order.feeMinor, orderDrawer.order.currency) }}</div>
          </div>
          <div>
            <div class="lbl">调账</div>
            <div class="val">{{ amount(orderDrawer.order.adjustMinor, orderDrawer.order.currency) }}</div>
          </div>
          <div>
            <div class="lbl">出款净额</div>
            <div class="val accent">{{ amount(orderDrawer.order.netMinor, orderDrawer.order.currency) }}</div>
          </div>
        </div>

        <div v-if="orderDrawer.order.failReason" class="fail-box">
          失败原因：{{ orderDrawer.order.failReason }}
        </div>

        <el-skeleton v-if="orderDrawer.loading" :rows="5" animated />
        <el-table v-else :data="orderDrawer.items" size="small" max-height="360">
          <el-table-column prop="sourceType" label="类型" width="110" />
          <el-table-column class-name="font-mono" prop="sourceNo" label="来源单号" min-width="210" />
          <el-table-column prop="bizDate" label="业务日期" width="110" />
          <el-table-column label="金额" width="140" align="right">
            <template #default="{ row }">
              <span class="num" :class="{ muted: row.amountMinor < 0 }">
                {{ amount(row.amountMinor, row.currency) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="币种" width="90">
            <template #default="{ row }">{{ currencyText(row.currency) }}</template>
          </el-table-column>
        </el-table>

        <div v-if="(orderDrawer.approvals || []).length" class="trail-box">
          <div class="trail-title">审批轨迹</div>
          <el-timeline>
            <el-timeline-item
              v-for="a in orderDrawer.approvals"
              :key="a.approvalNo"
              :timestamp="a.approvedAt"
              :type="a.result === 'PASS' ? 'success' : a.result === 'REJECT' ? 'danger' : 'primary'"
            >
              <span class="trail-action">
                {{ a.result === 'APPLY' ? '提交复核' : a.result === 'PASS' ? '复核通过' : '复核退回' }}
              </span>
              <span class="muted"> · {{ a.approver }}</span>
              <div v-if="a.remark" class="muted">{{ a.remark }}</div>
            </el-timeline-item>
          </el-timeline>
        </div>
      </div>
      <template #footer>
        <div v-if="orderDrawer.order" class="dlg-footer">
          <div class="dlg-footer-main">
            <el-button v-if="orderDrawer.order.status === 'CALCULATED'" v-perm="'settlement:payout'" type="primary" size="small"
              @click="actOrder('submit')">提交复核</el-button>
            <el-button v-if="orderDrawer.order.status === 'REJECTED'" v-perm="'settlement:payout'" type="primary" size="small"
              @click="actOrder('submit')">重新提交复核</el-button>
            <el-button v-if="orderDrawer.order.status === 'PENDING_APPROVAL'" v-perm="'settlement:approve'" type="success" size="small"
              @click="actOrder('approve')">复核通过</el-button>
            <el-button v-if="orderDrawer.order.status === 'PENDING_APPROVAL'" v-perm="'settlement:return'" type="danger" size="small"
              @click="actOrder('reject')">退回</el-button>
            <el-button v-if="orderDrawer.order.status === 'SUBMITTED'" v-perm="'settlement:payout'" type="success" size="small"
              @click="actOrder('complete')">确认到账</el-button>
            <el-button v-if="orderDrawer.order.status === 'SUBMITTED'" v-perm="'settlement:return'" type="danger" size="small"
              @click="actOrder('fail')">出款失败</el-button>
            <el-button v-if="orderDrawer.order.status === 'SUBMITTED' || orderDrawer.order.status === 'SUCCESS'"
              v-perm="'settlement:return'" size="small" @click="actOrder('return')">银行退票</el-button>
            <el-button v-perm="'settlement:view'" size="small" @click="actOrder('file')">结算文件</el-button>
          </div>
          <el-button size="small" @click="orderDrawer.open = false">关闭</el-button>
        </div>
        <el-button v-else size="small" @click="orderDrawer.open = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="scheduleDialog.open" title="结算政策" width="480px" append-to-body>
      <el-form :model="scheduleDialog.form" label-width="96px">
        <el-form-item label="作用范围">
          <el-select v-model="scheduleDialog.form.scope" style="width: 100%">
            <el-option label="全局 GLOBAL" value="GLOBAL" />
            <el-option label="按商户" value="MERCHANT" />
            <el-option label="按通道" value="CHANNEL" />
            <el-option label="按币种" value="CURRENCY" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="scheduleDialog.form.scope !== 'GLOBAL'" label="范围取值">
          <el-input v-model="scheduleDialog.form.scopeRef" placeholder="商户号 / 通道码 / 币种" />
        </el-form-item>
        <el-form-item label="结算周期">
          <el-select v-model="scheduleDialog.form.cycleType" style="width: 100%">
            <el-option label="T+0 实时" value="T0" />
            <el-option label="T+1" value="T1" />
            <el-option label="T+3" value="T3" />
            <el-option label="周结 WEEKLY" value="WEEKLY" />
            <el-option label="月结 MONTHLY" value="MONTHLY" />
          </el-select>
        </el-form-item>
        <el-form-item label="日切时点">
          <el-input v-model="scheduleDialog.form.cutoffTime" placeholder="23:59:59" />
        </el-form-item>
        <el-form-item label="起打金额">
          <el-input v-model="scheduleDialog.form.minAmount" type="number" placeholder="不足则顺延，0 表示不限">
            <template #append>{{ currencyText(scheduleDialog.form.currency === '*' ? 'CNY' : scheduleDialog.form.currency) }}</template>
          </el-input>
        </el-form-item>
        <el-form-item label="适用币种">
          <el-input v-model="scheduleDialog.form.currency" placeholder="填币种代码，* 表示全部" />
        </el-form-item>
        <el-form-item label="节假日">
          <el-select v-model="scheduleDialog.form.holidayRule" style="width: 100%">
            <el-option label="顺延到下一工作日" value="NEXT" />
            <el-option label="提前到最近工作日" value="WORKDAY" />
            <el-option label="不顺延" value="NONE" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="scheduleDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="scheduleDialog.submitting" @click="submitSchedule">保存</el-button>
      </template>
    </el-dialog>

    <DetailDialog
      v-model="detail.open"
      :title="detail.title"
      :subject="detail.subject"
      :subtitle="detail.subtitle"
      :status="detail.status"
      :fields="detail.fields"
      width="560px"
    />
  </div>
</template>

<style scoped>
:deep(.el-table .cell) {
  white-space: normal;
  word-break: break-all;
}

/* 弹窗正文留白由全局 .el-dialog__body 统一给，这里只补底部收边 */
.drawer-body {
  padding: 0 0 12px;
}

.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 0 14px;
}

.drawer-title {
  font-family: 'SF Mono', Consolas, monospace;
  font-size: 17px;
  font-weight: 700;
}

.summary {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  margin-bottom: 16px;
  padding: 14px 16px;
  background: #fbfcfe;
  border: 1px solid var(--line);
  border-radius: 8px;
}

.lbl {
  font-size: 12px;
  color: var(--muted);
}

.val {
  font-family: 'SF Mono', Consolas, monospace;
  font-weight: 600;
  margin-top: 4px;
}

.accent {
  color: var(--brand);
}

.strong {
  font-weight: 700;
}

/* 出款单 4 列汇总：金额、费用、调账、净额要在一行里对齐比较 */
.summary:has(> div:nth-child(4)) {
  grid-template-columns: repeat(4, 1fr);
}

.fail-box {
  margin-bottom: 14px;
  padding: 10px 12px;
  border: 1px solid #f5c2c7;
  border-radius: 6px;
  background: #fff6f6;
  color: #b42318;
  font-size: 13px;
}

/* 出款单流程条：提交复核 → 复核 → 银行打款 */
.order-steps {
  margin: 6px 0 18px;
}

.order-steps :deep(.el-step__description) {
  font-size: 12px;
  line-height: 1.5;
}

/* 审批轨迹：只读留痕，跟着单据走 */
.trail-box {
  margin-top: 18px;
  padding: 12px 14px 2px;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  background: #fafbfc;
}

.trail-title {
  margin-bottom: 10px;
  font-size: 13px;
  font-weight: 600;
  color: #303133;
}

.trail-action {
  font-size: 13px;
  color: #303133;
}

/* 出款单脚部：左边是状态相关的出款动作，右边关闭 */
.dlg-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.dlg-footer-main {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
</style>



