<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import api from '@/api'
import chaipayApi from '@/api/chaipay'
import merchantApi from '@/api/merchant'
import PaymentDetailDialog from '@/components/PaymentDetailDialog.vue'
import TraceDialog from '@/components/TraceDialog.vue'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { amount, statusText, statusType, time, channelName, currencyText } from '@/lib/format'

const route = useRoute()

const list = ref([])
const merchants = ref([])
const merchantLoading = ref(false)
const loading = ref(false)
const filter = reactive({ merchantNo: '', status: '', limit: 200 })
const { page, size, total, rows } = usePager(list)

const detail = reactive({ open: false, intentNo: '' })
/** 链路就地看：一笔单从受理到通知的每一段都在弹框里，不切页面 */
const trace = reactive({ open: false, intentNo: '' })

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

/* ---------- 财付宝渠道对账单：按日落库的 CSV，直接在弹框里看 ---------- */
const bill = reactive({ open: false, loading: false, date: today(), csv: '' })

function today() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

async function loadBill() {
  bill.loading = true
  try {
    bill.csv = await chaipayApi.bill(bill.date)
  } catch (e) {
    bill.csv = ''
    ElMessage.error('拉取对账单失败：' + e.message)
  } finally {
    bill.loading = false
  }
}

function openBill() {
  bill.date = today()
  bill.csv = ''
  bill.open = true
  loadBill()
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
        <el-button @click="openBill">财付宝对账单</el-button>
        <el-button @click="load">刷新</el-button>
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

    <PaymentDetailDialog v-model="detail.open" :intent-no="detail.intentNo" @changed="load" />
    <TraceDialog v-model="trace.open" :intent-no="trace.intentNo" />

    <el-dialog v-model="bill.open" title="财付宝对账单" width="720px" append-to-body>
      <el-form label-width="72px" size="small">
        <el-form-item label="对账日">
          <el-date-picker v-model="bill.date" type="date" value-format="YYYY-MM-DD" size="small" style="width: 170px" @change="loadBill" />
        </el-form-item>
      </el-form>
      <el-input v-model="bill.csv" type="textarea" :rows="16" readonly class="mono" placeholder="当天没有对账单" />
      <template #footer>
        <el-button size="small" :loading="bill.loading" @click="loadBill">重新拉取</el-button>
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
</style>
