<script setup>
import { onMounted, reactive, ref } from 'vue'
import api from '@/api'
import DetailDialog from '@/components/DetailDialog.vue'
import PaymentDetailDialog from '@/components/PaymentDetailDialog.vue'
import { amount, statusText, statusType, time, channelName, countryText, currencyText, intentTail } from '@/lib/format'

/** 异常池：服务端分页，total 是时间范围内全部待处理笔数 */
const loading = ref(false)
const data = ref([])
const counts = ref({})
const summaryTotal = ref(0)
const page = ref(1)
const size = ref(20)
const total = ref(0)
const filter = reactive({ hours: 24, type: '' })

const TYPES = {
  TIMEOUT_UNKNOWN: { text: '超时未知', type: 'danger' },
  PENDING_3DS: { text: '3DS 超时', type: 'warning' },
  UNCAPPED: { text: '已授权未收款', type: 'warning' },
  REFUND_FAILED: { text: '退款失败', type: 'danger' }
}

const detail = reactive({ open: false, subject: '', subtitle: '', status: null, fields: [], intentNo: '' })
const payDialog = reactive({ open: false, intentNo: '' })

function showDetail(row) {
  detail.intentNo = row.intentNo || ''
  detail.subject = row.intentNo ? intentTail(row.intentNo) : '未知交易'
  detail.subtitle = `${row.merchantName || '未知商户'}`
  detail.status = { text: typeText(row.type), type: typeTag(row.type) }
  detail.fields = [
    { label: '异常类型', value: typeText(row.type) },
    { label: '交易单号', value: row.intentNo, mono: true },
    { label: '商户', value: row.merchantName },
    { label: '金额', value: `${amount(row.amountMinor, row.currency)} ${currencyText(row.currency)}`, mono: true },
    { label: '通道', value: row.channelCode ? channelName(row.channelCode) : '-' },
    { label: '当前状态', value: statusText(row.status) },
    { label: '持续时长', value: `${row.ageHours} 小时` },
    { label: '起点', value: time(row.since) },
    { label: '处理建议', value: row.hint }
  ]
  detail.open = true
}

function typeText(t) {
  return TYPES[t]?.text || t
}

function typeTag(t) {
  return TYPES[t]?.type || 'info'
}

function count(t) {
  return Number(counts.value[t] || 0)
}

async function load() {
  loading.value = true
  try {
    const res = await api.anomalies({ hours: filter.hours, type: filter.type, pageNum: page.value, pageSize: size.value })
    data.value = res.rows || []
    counts.value = res.counts || {}
    summaryTotal.value = Number(res.total || 0)
    total.value = summaryTotal.value
  } finally {
    loading.value = false
  }
}

function search() {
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

function reset() {
  filter.hours = 24
  filter.type = ''
  search()
}

function openPayment(intentNo) {
  if (!intentNo) return
  payDialog.intentNo = intentNo
  payDialog.open = true
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>异常交易</h2>
      </div>
    </div>

    <div class="summary">
      <div class="s-item bad">
        <div class="lbl">超时未知</div>
        <div class="val">{{ count('TIMEOUT_UNKNOWN') }}</div>
      </div>
      <div class="s-item warn">
        <div class="lbl">3DS 超时</div>
        <div class="val">{{ count('PENDING_3DS') }}</div>
      </div>
      <div class="s-item warn">
        <div class="lbl">已授权未收款</div>
        <div class="val">{{ count('UNCAPPED') }}</div>
      </div>
      <div class="s-item bad">
        <div class="lbl">退款失败</div>
        <div class="val">{{ count('REFUND_FAILED') }}</div>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="时间范围">
            <el-select v-model="filter.hours" style="width: 150px" @change="search">
              <el-option :value="24" label="最近 24 小时" />
              <el-option :value="168" label="最近 7 天" />
              <el-option :value="720" label="最近 30 天" />
            </el-select>
          </el-form-item>
          <el-form-item label="类型">
            <el-select v-model="filter.type" clearable placeholder="全部类型" style="width: 170px" @change="search">
              <el-option v-for="(v, k) in TYPES" :key="k" :label="v.text" :value="k" />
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
        <h3>待处理清单</h3>
        <span class="hint">时间范围内共 {{ summaryTotal }} 笔待处理</span>
      </div>
      <el-table v-loading="loading" :data="data" size="small" stripe>
        <el-table-column label="类型" width="120">
          <template #default="{ row }">
            <el-tag size="small" :type="typeTag(row.type)">{{ typeText(row.type) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="交易单号" min-width="230">
          <template #default="{ row }">
            <span v-if="row.intentNo" class="mono">{{ row.intentNo }}</span>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="商户" min-width="170" show-overflow-tooltip>
          <template #default="{ row }">{{ row.merchantName || row.merchantNo || '未知商户' }}</template>
        </el-table-column>
        <el-table-column label="金额" width="140" align="right">
          <template #default="{ row }"><span class="num">{{ amount(row.amountMinor, row.currency) }}</span> <span class="muted">{{ currencyText(row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="通道" width="150">
          <template #default="{ row }"><span class="muted">{{ row.channelCode ? channelName(row.channelCode) : '-' }}</span></template>
        </el-table-column>
        <el-table-column label="当前状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="持续" width="90" align="right">
          <template #default="{ row }"><span class="num">{{ row.ageHours }}h</span></template>
        </el-table-column>
        <el-table-column label="起点" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.since) }}</span></template>
        </el-table-column>
        <el-table-column prop="hint" label="处理建议" min-width="280" show-overflow-tooltip />
        <el-table-column fixed="right" label="操作" width="140">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="showDetail(row)">详情</el-button>
            <el-button link type="primary" size="small" @click="openPayment(row.intentNo)">去处理</el-button>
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

    <DetailDialog
      v-model="detail.open"
      title="异常交易详情"
      :subject="detail.subject"
      :subtitle="detail.subtitle"
      :status="detail.status"
      :fields="detail.fields"
      width="620px"
    >
      <template #actions>
        <el-button v-if="detail.intentNo" size="small" type="primary" plain @click="openPayment(detail.intentNo)">查看该笔交易</el-button>
      </template>
    </DetailDialog>

    <PaymentDetailDialog v-model="payDialog.open" :intent-no="payDialog.intentNo" />
  </div>
</template>

<style scoped>
.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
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

.s-item.warn .val {
  color: var(--warn);
}

.s-item.bad .val {
  color: var(--bad);
}
</style>
