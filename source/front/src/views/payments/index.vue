<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import paymentApi from '@/api/payment'
import merchantApi from '@/api/merchant'
import PaymentDetailDialog from '@/components/PaymentDetailDialog.vue'
import TraceDialog from '@/components/TraceDialog.vue'
import { amount, statusText, statusType, time, channelName, currencyText } from '@/lib/format'

const route = useRoute()

const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const merchants = ref([])
const merchantLoading = ref(false)
const loading = ref(false)
const filter = reactive({ merchantNo: '', status: '', range: [day(), day()] })

const detail = reactive({ open: false, intentNo: '' })
/** 链路就地看：一笔单从受理到通知的每一段都在弹框里，不切页面 */
const trace = reactive({ open: false, intentNo: '' })

const statuses = ['CREATED', 'AUTHORIZING', 'AUTHORIZED', 'CAPTURED', 'PARTIALLY_REFUNDED', 'REFUNDED', 'FAILED', 'VOIDED']

/** 本地日期，不走 UTC——晚上八点后 toISOString 会算成明天 */
function day(offset = 0) {
  const d = new Date()
  d.setDate(d.getDate() + offset)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

/** 交易一天六万多笔，默认只看今天；要核更早的账就按日期选区间，单次上限 31 天由后端把关 */
const SHORTCUTS = [
  { text: '今天', value: () => [day(), day()] },
  { text: '昨天', value: () => [day(-1), day(-1)] },
  { text: '近 7 天', value: () => [day(-6), day()] },
  { text: '近 30 天', value: () => [day(-29), day()] }
]

async function load() {
  loading.value = true
  try {
    const params = {
      pageNum: page.value,
      pageSize: size.value,
      from: filter.range?.[0],
      to: filter.range?.[1]
    }
    if (filter.merchantNo) params.merchantNo = filter.merchantNo
    if (filter.status) params.status = filter.status
    const res = await paymentApi.page(params)
    rows.value = res.list || []
    total.value = Number(res.total || 0)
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
  filter.range = [day(), day()]
  page.value = 1
  load()
}

function changePage(p) {
  page.value = p
  load()
}

function changeSize(s) {
  size.value = s
  page.value = 1
  load()
}

/** 商户上万条，下拉改成远程检索，输入商户号或名称再查 */
async function searchMerchants(keyword = '') {
  merchantLoading.value = true
  try {
    merchants.value = await merchantApi.options(keyword, 20)
  } finally {
    merchantLoading.value = false
  }
}

function openDetail(row) {
  detail.intentNo = row.intentNo
  detail.open = true
}

function openTrace(row) {
  trace.intentNo = row.intentNo
  trace.open = true
}

/* ---------- 日对账单：交易、退款、手续费、净额一次看全 ---------- */
const bill = reactive({
  open: false,
  loading: false,
  date: today(),
  totals: [],
  merchants: [],
  details: []
})

function today() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

async function loadBill() {
  bill.loading = true
  try {
    const res = await paymentApi.bill(bill.date)
    bill.totals = res.totals || []
    bill.merchants = res.merchants || []
    bill.details = res.details || []
  } catch (e) {
    bill.totals = []
    bill.merchants = []
    bill.details = []
    ElMessage.error('拉取对账单失败：' + e.message)
  } finally {
    bill.loading = false
  }
}

function openBill() {
  bill.date = today()
  bill.open = true
  loadBill()
}

/** 导出当日明细：字段与页面表格一致，财务可直接进 Excel 复核 */
function exportBill() {
  if (!bill.details.length) {
    ElMessage.warning('当天没有交易明细')
    return
  }
  const head = ['时间', '平台单号', '商户单号', '商户号', '商户名称', '金额', '币种', '手续费(分)', '状态']
  const lines = bill.details.map(d => [
    d.createdAt, d.intentNo, d.orderNo, d.merchantNo, d.merchantName,
    (d.amountMinor / 100).toFixed(2), d.currency, d.feeMinor, statusText(d.status)
  ])
  const csv = [head, ...lines].map(r => r.map(v => `"${v ?? ''}"`).join(',')).join('\n')
  const blob = new Blob(['\ufeff' + csv], { type: 'text/csv;charset=utf-8' })
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = `对账单_${bill.date}.csv`
  a.click()
  URL.revokeObjectURL(a.href)
}

onMounted(async () => {
  if (route.query.merchantNo) filter.merchantNo = String(route.query.merchantNo)
  if (route.query.status) filter.status = String(route.query.status)
  await searchMerchants(filter.merchantNo || '')
  await load()
  if (route.query.intentNo) openDetail({ intentNo: String(route.query.intentNo) })
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>交易</h2>
      </div>
      <div class="toolbar">
        <el-button @click="openBill">日对账单</el-button>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="商户">
            <el-select v-model="filter.merchantNo" filterable remote clearable reserve-keyword
              :remote-method="searchMerchants" :loading="merchantLoading"
              placeholder="输入商户号/名称检索" style="width: 240px" @change="search">
              <el-option v-for="m in merchants" :key="m.merchantNo" :label="`${m.name} (${m.merchantNo})`" :value="m.merchantNo" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="filter.status" clearable placeholder="全部状态" style="width: 150px" @change="search">
              <el-option v-for="s in statuses" :key="s" :label="statusText(s)" :value="s" />
            </el-select>
          </el-form-item>
          <el-form-item label="时间">
            <el-date-picker v-model="filter.range" type="daterange" value-format="YYYY-MM-DD"
              :clearable="false" :shortcuts="SHORTCUTS" range-separator="至"
              start-placeholder="起始日" end-placeholder="截止日"
              style="width: 260px" @change="search" />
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
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column label="交易单号" min-width="270" class-name="no-cell">
          <template #default="{ row }">
            <div class="no">{{ row.orderNo || '-' }}</div>
            <div class="no sub">平台单号 {{ row.intentNo || '-' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="160" align="right">
          <template #default="{ row }">
            <span class="num">{{ amount(row.amountMinor, row.currency) }}</span>
            <span class="unit">{{ currencyText(row.currency) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结算" width="170" align="right">
          <template #default="{ row }">
            <span v-if="row.settleCurrency !== row.currency" class="num">
              {{ amount(row.settleAmountMinor, row.settleCurrency) }}
            </span>
            <span v-if="row.settleCurrency !== row.currency" class="unit">{{ currencyText(row.settleCurrency) }}</span>
            <span v-else class="muted">同币种结算</span>
          </template>
        </el-table-column>
        <el-table-column label="汇率" width="100" align="right">
          <template #default="{ row }">
            <span class="num muted">{{ row.fxRate || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="通道" width="150">
          <template #default="{ row }">
            <span>{{ channelName(row.channelCode) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="120">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
            <el-button link type="primary" size="small" @click="openTrace(row)">链路</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="list-footer">
        <ListPager
          :current-page="page"
          :page-size="size"
          :total="total"
          @current-change="changePage"
          @size-change="changeSize"
        />
      </div>
    </el-card>

    <PaymentDetailDialog v-model="detail.open" :intent-no="detail.intentNo" @changed="load" />
    <TraceDialog v-model="trace.open" :intent-no="trace.intentNo" />

    <el-dialog v-model="bill.open" title="日对账单" width="900px" append-to-body>
      <div class="bill-head">
        <el-date-picker v-model="bill.date" type="date" value-format="YYYY-MM-DD" size="small"
          :clearable="false" style="width: 160px" @change="loadBill" />
        <span class="bill-note">口径：交易按创建时间归日，退款按退款单发起时间归日；净额 = 交易金额 − 退款金额 − 手续费</span>
        <el-button size="small" :disabled="!bill.details.length" @click="exportBill">导出明细</el-button>
      </div>

      <h4 class="bill-title">按币种汇总</h4>
      <el-table v-loading="bill.loading" :data="bill.totals" size="small" border empty-text="当日无交易">
        <el-table-column label="币种" width="90">
          <template #default="{ row }">{{ currencyText(row.currency) }}</template>
        </el-table-column>
        <el-table-column label="交易笔数" width="100" align="right" prop="txCount" />
        <el-table-column label="交易金额" align="right">
          <template #default="{ row }">{{ amount(row.grossMinor, row.currency) }}</template>
        </el-table-column>
        <el-table-column label="手续费" align="right">
          <template #default="{ row }">{{ amount(row.feeMinor, row.currency) }}</template>
        </el-table-column>
        <el-table-column label="退款笔数" width="100" align="right" prop="refundCount" />
        <el-table-column label="退款金额" align="right">
          <template #default="{ row }">{{ amount(row.refundMinor, row.currency) }}</template>
        </el-table-column>
        <el-table-column label="应结净额" align="right">
          <template #default="{ row }">
            <b>{{ amount(row.netMinor, row.currency) }}</b>
          </template>
        </el-table-column>
      </el-table>

      <h4 class="bill-title">商户前 50</h4>
      <el-table :data="bill.merchants" size="small" border max-height="220" empty-text="当日无交易">
        <el-table-column label="商户" min-width="220">
          <template #default="{ row }">
            <div>{{ row.merchantName || '-' }}</div>
            <div class="no sub">{{ row.merchantNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="币种" width="80">
          <template #default="{ row }">{{ currencyText(row.currency) }}</template>
        </el-table-column>
        <el-table-column label="笔数" width="90" align="right" prop="txCount" />
        <el-table-column label="交易金额" align="right">
          <template #default="{ row }">{{ amount(row.grossMinor, row.currency) }}</template>
        </el-table-column>
        <el-table-column label="手续费" align="right">
          <template #default="{ row }">{{ amount(row.feeMinor, row.currency) }}</template>
        </el-table-column>
      </el-table>

      <h4 class="bill-title">当日明细（最近 200 笔）</h4>
      <el-table :data="bill.details" size="small" border max-height="300" empty-text="当日无交易">
        <el-table-column label="时间" width="150">
          <template #default="{ row }">{{ time(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="平台单号" min-width="190">
          <template #default="{ row }"><span class="mono">{{ row.intentNo }}</span></template>
        </el-table-column>
        <el-table-column label="商户" min-width="180">
          <template #default="{ row }">{{ row.merchantName || row.merchantNo }}</template>
        </el-table-column>
        <el-table-column label="金额" width="150" align="right">
          <template #default="{ row }">{{ amount(row.amountMinor, row.currency) }} {{ row.currency }}</template>
        </el-table-column>
        <el-table-column label="手续费" width="110" align="right">
          <template #default="{ row }">{{ amount(row.feeMinor, row.currency) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
      </el-table>

      <template #footer>
        <el-button size="small" type="primary" @click="bill.open = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
/* 单号一律完整展示，宽了就换行，不省略号 */
:deep(.no-cell .cell) {
  white-space: normal;
  word-break: break-all;
}

.no {
  font-size: 13px;
  font-weight: 600;
  color: #1b2a3a;
  letter-spacing: 0.2px;
}

.no.sub {
  margin-top: 2px;
  font-size: 11px;
  font-weight: 400;
  color: #9bb0c2;
}

.unit {
  margin-left: 4px;
  font-size: 12px;
  color: var(--muted);
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
}

.bill-head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}

.bill-note {
  flex: 1;
  font-size: 12px;
  color: var(--muted);
}

.bill-title {
  margin: 14px 0 6px;
  font-size: 13px;
  font-weight: 600;
  color: #1b2a3a;
}
</style>
