<script setup>
import { onMounted, reactive, ref } from 'vue'
import riskApi from '@/api/risk'
import DetailDialog from '@/components/DetailDialog.vue'
import PaymentDetailDialog from '@/components/PaymentDetailDialog.vue'
import { statusText, statusType, time } from '@/lib/format'

/** 风控事件列表：服务端分页，total 是库里命中总数，不再只取前 N 条再前端切页 */
const loading = ref(false)
const list = ref([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const summary = reactive({ total: 0, stepUp: 0, reject: 0 })
const filter = reactive({ merchantNo: '', decision: '' })

const detail = reactive({ open: false, subject: '', subtitle: '', status: null, fields: [], intentNo: '' })
const payDialog = reactive({ open: false, intentNo: '' })

function showDetail(row) {
  detail.intentNo = row.intentNo || ''
  detail.subject = row.intentNo || `风控事件 #${row.id ?? ''}`
  detail.subtitle = `${row.merchantNo} · ${time(row.createdAt)}`
  detail.status = { text: statusText(row.decision), type: statusType(row.decision) }
  detail.fields = [
    { label: '触发时间', value: time(row.createdAt) },
    { label: '商户号', value: row.merchantNo },
    { label: '交易单号', value: row.intentNo, mono: true },
    { label: '决策', value: statusText(row.decision) },
    { label: '评分', value: row.score, mono: true },
    { label: '命中原因', value: row.reason }
  ]
  detail.open = true
}

async function load() {
  loading.value = true
  try {
    const params = { pageNum: page.value, pageSize: size.value }
    if (filter.merchantNo) params.merchantNo = filter.merchantNo.trim()
    if (filter.decision) params.decision = filter.decision
    const res = await riskApi.eventPage(params)
    list.value = res.list || []
    total.value = Number(res.total || 0)
    Object.assign(summary, await riskApi.summary())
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
  filter.decision = ''
  search()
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

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>风控事件</h2>
      </div>
    </div>

    <div class="summary">
      <div class="s-item">
        <div class="lbl">命中总数</div>
        <div class="val">{{ summary.total }}</div>
      </div>
      <div class="s-item warn">
        <div class="lbl">升验（SCA / 3DS）</div>
        <div class="val">{{ summary.stepUp }}</div>
      </div>
      <div class="s-item bad">
        <div class="lbl">拒绝</div>
        <div class="val">{{ summary.reject }}</div>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="商户号">
            <el-input v-model="filter.merchantNo" clearable style="width: 200px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="决策">
            <el-select v-model="filter.decision" clearable placeholder="全部决策" style="width: 150px" @change="search">
              <el-option label="升验" value="STEP_UP" />
              <el-option label="拒绝" value="REJECT" />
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
        <h3>命中记录</h3>
        <span class="hint">共 {{ total }} 条</span>
      </div>
      <el-table v-loading="loading" :data="list" size="small" stripe>
        <el-table-column label="触发时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column prop="merchantNo" label="商户号" width="150" />
        <el-table-column label="交易单号" min-width="190">
          <template #default="{ row }">
            <el-button v-if="row.intentNo" link type="primary" @click="openPayment(row.intentNo)">{{ row.intentNo }}</el-button>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="决策" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.decision)">{{ statusText(row.decision) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column align="right" prop="score" label="评分" width="80" />
        <el-table-column prop="reason" label="命中原因" min-width="320" show-overflow-tooltip />
        <el-table-column fixed="right" label="操作" width="80">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="showDetail(row)">详情</el-button>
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
      title="风控事件详情"
      :subject="detail.subject"
      :subtitle="detail.subtitle"
      :status="detail.status"
      :fields="detail.fields"
      width="600px"
    >
      <template #actions>
        <el-button v-if="detail.intentNo" size="small" type="primary" plain @click="openPayment(detail.intentNo)">查看该笔交易</el-button>
      </template>
    </DetailDialog>

    <PaymentDetailDialog v-model="payDialog.open" :intent-no="payDialog.intentNo" />
  </div>
</template>

<style scoped>
.summary {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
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
