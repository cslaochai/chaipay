<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import refundApi from '@/api/refund'
import DetailDialog from '@/components/DetailDialog.vue'
import PaymentDetailDialog from '@/components/PaymentDetailDialog.vue'
import { money, statusText, statusType, time } from '@/lib/format'

/**
 * 退款台账：只读，两个来源并在一张表。
 *
 * 平台代客退款（挂客服工单，大额过资金复核）与商户经开放平台 /trade/refund 自主发起的退款，
 * 在这里按发起时间排成一条线；退款不从这页发起，入口在交易详情。
 */
const route = useRoute()
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const filter = reactive({ merchantNo: '', status: '', refundNo: '', intentNo: '', source: '', range: [day(), day()] })
const summary = reactive({ total: 0, succeeded: 0, pending: 0, failed: 0 })

const SOURCE_TEXT = { PLATFORM: '平台代客', MERCHANT: '商户自主' }

/** 本地日期，不走 UTC */
function day(offset = 0) {
  const d = new Date()
  d.setDate(d.getDate() + offset)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const SHORTCUTS = [
  { text: '今天', value: () => [day(), day()] },
  { text: '昨天', value: () => [day(-1), day(-1)] },
  { text: '近 7 天', value: () => [day(-6), day()] },
  { text: '近 30 天', value: () => [day(-29), day()] }
]

const detail = reactive({ open: false, subject: '', subtitle: '', status: null, fields: [], intentNo: '' })
const payDialog = reactive({ open: false, intentNo: '' })

/** CREATED 是「已落单、等资金复核」，对运营就是待审批 */
function refundStatusText(s) {
  return s === 'CREATED' ? '待审批' : statusText(s)
}

function sourceText(s) {
  return SOURCE_TEXT[s] || '-'
}

/** 查询条件，列表与汇总同源 */
function conditions() {
  const params = { from: filter.range?.[0], to: filter.range?.[1] }
  if (filter.merchantNo) params.merchantNo = filter.merchantNo.trim()
  if (filter.intentNo) params.intentNo = filter.intentNo.trim()
  if (filter.refundNo) params.refundNo = filter.refundNo.trim()
  if (filter.status) params.status = filter.status
  if (filter.source) params.source = filter.source
  return params
}

function showDetail(row) {
  detail.intentNo = row.intentNo || ''
  detail.subject = row.refundNo
  detail.subtitle = `${sourceText(row.source)} · 原交易 ${row.intentNo || '-'}`
  detail.status = { text: refundStatusText(row.status), type: statusType(row.status) }
  const fields = [
    { label: '退款单号', value: row.refundNo, mono: true },
    { label: '退款来源', value: sourceText(row.source) },
    { label: '原交易单号', value: row.intentNo, mono: true },
    { label: '商户号', value: row.merchantNo },
    { label: '退款金额', value: money(row.amountMinor, row.currency), mono: true, strong: true }
  ]
  // 只有平台代客退款才有结算结转、手续费冲回、工单和操作人；商户自主退款这几项没值就不摆出来
  if (row.settleAmountMinor) {
    fields.push({ label: '结算金额', value: money(row.settleAmountMinor, row.currency), mono: true })
  }
  if (row.feeMinor) {
    fields.push({ label: '手续费冲回', value: money(row.feeMinor, row.currency), mono: true })
  }
  if (row.ticketNo) {
    fields.push({ label: '客服工单', value: row.ticketNo, mono: true })
  }
  if (row.operator) {
    fields.push({ label: '操作人', value: row.operator })
  }
  if (row.reason) {
    fields.push({ label: '退款原因', value: row.reason })
  }
  fields.push({ label: '发起时间', value: time(row.createdAt) })
  detail.fields = fields
  detail.open = true
}

async function load() {
  loading.value = true
  try {
    const res = await refundApi.ledger({ ...conditions(), pageNum: page.value, pageSize: size.value })
    rows.value = res.list || []
    total.value = Number(res.total || 0)
  } finally {
    loading.value = false
  }
}

async function loadSummary() {
  try {
    const res = await refundApi.ledgerSummary(conditions())
    summary.total = Number(res.total || 0)
    summary.succeeded = Number(res.succeeded || 0)
    summary.pending = Number(res.pending || 0)
    summary.failed = Number(res.failed || 0)
  } catch {
    summary.total = 0
    summary.succeeded = 0
    summary.pending = 0
    summary.failed = 0
  }
}

function search() {
  page.value = 1
  load()
  loadSummary()
}

function reset() {
  filter.merchantNo = ''
  filter.status = ''
  filter.refundNo = ''
  filter.intentNo = ''
  filter.source = ''
  filter.range = [day(), day()]
  page.value = 1
  load()
  loadSummary()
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

function openPayment(intentNo) {
  if (!intentNo) return
  payDialog.intentNo = intentNo
  payDialog.open = true
}

onMounted(() => {
  if (route.query.merchantNo) filter.merchantNo = String(route.query.merchantNo)
  if (route.query.refundNo) filter.refundNo = String(route.query.refundNo)
  if (route.query.intentNo) filter.intentNo = String(route.query.intentNo)
  load()
  loadSummary()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>退款管理</h2>
        <p class="page-note">商户自主退款与平台代客退款合并列账；代客退款从交易详情发起，须挂客服工单，超过复核线转资金复核。</p>
      </div>
    </div>

    <div class="summary">
      <div class="s-item">
        <div class="lbl">退款笔数</div>
        <div class="val">{{ summary.total }}</div>
      </div>
      <div class="s-item ok">
        <div class="lbl">退款成功</div>
        <div class="val">{{ summary.succeeded }}</div>
      </div>
      <div class="s-item warn">
        <div class="lbl">待审批</div>
        <div class="val">{{ summary.pending }}</div>
      </div>
      <div class="s-item bad">
        <div class="lbl">退款失败</div>
        <div class="val">{{ summary.failed }}</div>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="时间">
            <el-date-picker v-model="filter.range" type="daterange" value-format="YYYY-MM-DD"
              :clearable="false" :shortcuts="SHORTCUTS" range-separator="至"
              start-placeholder="起始日" end-placeholder="截止日"
              style="width: 260px" @change="search" />
          </el-form-item>
          <el-form-item label="来源">
            <el-select v-model="filter.source" clearable placeholder="全部来源" style="width: 130px" @change="search">
              <el-option label="平台代客" value="PLATFORM" />
              <el-option label="商户自主" value="MERCHANT" />
            </el-select>
          </el-form-item>
          <el-form-item label="商户号">
            <el-input v-model="filter.merchantNo" clearable style="width: 170px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="退款单号">
            <el-input v-model="filter.refundNo" clearable style="width: 170px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="原交易单号">
            <el-input v-model="filter.intentNo" clearable style="width: 170px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="filter.status" clearable placeholder="全部状态" style="width: 130px" @change="search">
              <el-option label="成功" value="SUCCEEDED" />
              <el-option label="待审批" value="CREATED" />
              <el-option label="失败" value="FAILED" />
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
        <h3>退款单据</h3>
        <span class="hint">共 {{ total }} 条</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column class-name="font-mono" prop="refundNo" label="退款单号" min-width="180" />
        <el-table-column label="来源" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.source === 'MERCHANT' ? 'info' : 'warning'">
              {{ sourceText(row.source) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="原交易号" min-width="190">
          <template #default="{ row }">
            <el-button v-if="row.intentNo" link type="primary" @click="openPayment(row.intentNo)">{{ row.intentNo }}</el-button>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column prop="merchantNo" label="商户号" width="140" />
        <el-table-column label="退款金额" width="150" align="right">
          <template #default="{ row }"><span class="num">{{ money(row.amountMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="客服工单" width="170">
          <template #default="{ row }">
            <span v-if="row.ticketNo" class="font-mono">{{ row.ticketNo }}</span>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ refundStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="退款原因" min-width="160" show-overflow-tooltip />
        <el-table-column label="发起时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="80">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="showDetail(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="list-footer">
        <el-pagination
          :current-page="page"
          :page-size="size"
          :page-sizes="[20, 50, 100]"
          :total="total"
          background
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="changePage"
          @size-change="changeSize"
        />
      </div>
    </el-card>

    <DetailDialog
      v-model="detail.open"
      title="退款单详情"
      :subject="detail.subject"
      :subtitle="detail.subtitle"
      :status="detail.status"
      :fields="detail.fields"
      width="600px"
    >
      <template #actions>
        <el-button v-if="detail.intentNo" size="small" type="primary" plain @click="openPayment(detail.intentNo)">查看原交易</el-button>
      </template>
    </DetailDialog>

    <PaymentDetailDialog v-model="payDialog.open" :intent-no="payDialog.intentNo" @changed="search" />
  </div>
</template>

<style scoped>
.page-note {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--muted);
}

.summary {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
  margin-bottom: 12px;
}

.s-item {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 14px 16px;
}

.s-item .lbl {
  font-size: 12px;
  color: var(--muted);
}

.s-item .val {
  margin-top: 4px;
  font-size: 22px;
  font-weight: 700;
  font-family: 'SF Mono', Consolas, monospace;
}

.s-item.ok .val {
  color: var(--ok);
}

.s-item.warn .val {
  color: var(--warn);
}

.s-item.bad .val {
  color: var(--bad);
}
</style>
