<script setup>
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import api from '@/api/declaration'
import { amount, time, currencyText } from '@/lib/format'

const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const loading = ref(false)
const acting = ref('')
const filter = reactive({ status: '' })
const stats = reactive({ PENDING: 0, SUBMITTED: 0, ACCEPTED: 0, REJECTED: 0, CORRECTED: 0 })

async function load() {
  loading.value = true
  try {
    const params = { pageNum: page.value, pageSize: size.value }
    if (filter.status) params.status = filter.status
    const res = await api.page(params)
    rows.value = res.list || []
    total.value = Number(res.total || 0)
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  try {
    const res = await api.stats()
    for (const k of Object.keys(stats)) stats[k] = Number(res[k] || 0)
  } catch {
    for (const k of Object.keys(stats)) stats[k] = 0
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  filter.status = ''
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

async function submit(row) {
  acting.value = row.declarationNo
  try {
    await api.submit(row.declarationNo)
    ElMessage.success(`已报送 ${row.declarationNo}`)
    await load()
    await loadStats()
  } finally {
    acting.value = ''
  }
}

async function accept(row) {
  await ElMessageBox.confirm(
    `确认银行已受理申报单 ${row.declarationNo}？受理后该笔申报闭环。`,
    '受理确认',
    { type: 'warning', confirmButtonText: '确认受理', cancelButtonText: '取消' }
  )
  acting.value = row.declarationNo
  try {
    await api.accept(row.declarationNo)
    ElMessage.success(`已受理 ${row.declarationNo}`)
    await load()
    await loadStats()
  } finally {
    acting.value = ''
  }
}

function statusType(status) {
  if (status === 'ACCEPTED') return 'success'
  if (status === 'SUBMITTED') return 'warning'
  if (status === 'REJECTED' || status === 'CORRECTED') return 'danger'
  return 'info'
}

function statusText(status) {
  return {
    PENDING: '待报送',
    SUBMITTED: '已报送',
    ACCEPTED: '已受理',
    REJECTED: '被退回',
    CORRECTED: '已更正'
  }[status] || status
}

function tradeCodeText(code) {
  const map = {
    121010: '一般贸易出口收汇',
    122030: '未纳入海关统计的货物',
    223029: '其他私人旅行',
    227020: '电信服务',
    228010: '研发成果转让'
  }
  return map[code] || code
}

onMounted(() => {
  load()
  loadStats()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>涉外申报</h2>
      </div>
    </div>

    <div class="stat-row">
      <div class="stat">
        <div class="lbl">待报送</div>
        <div class="val warn">{{ stats.PENDING }}</div>
      </div>
      <div class="stat">
        <div class="lbl">已报送待受理</div>
        <div class="val">{{ stats.SUBMITTED }}</div>
      </div>
      <div class="stat">
        <div class="lbl">已受理</div>
        <div class="val ok">{{ stats.ACCEPTED }}</div>
      </div>
      <div class="stat">
        <div class="lbl">被退回 / 已更正</div>
        <div class="val">{{ stats.REJECTED + stats.CORRECTED }}</div>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="状态">
            <el-select v-model="filter.status" clearable placeholder="全部状态" style="width: 160px" @change="search">
              <el-option label="待报送" value="PENDING" />
              <el-option label="已报送" value="SUBMITTED" />
              <el-option label="已受理" value="ACCEPTED" />
              <el-option label="被退回" value="REJECTED" />
              <el-option label="已更正" value="CORRECTED" />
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
        <h3>申报单</h3>
        <span class="hint">共 {{ total }} 条</span>
      </div>
      <el-table :data="rows" v-loading="loading" size="small" stripe empty-text="暂无申报单">
        <el-table-column prop="declarationNo" label="申报号" min-width="190">
          <template #default="{ row }"><span class="mono">{{ row.declarationNo }}</span></template>
        </el-table-column>
        <el-table-column prop="refNo" label="关联单号" min-width="190">
          <template #default="{ row }"><span class="mono">{{ row.refNo }}</span></template>
        </el-table-column>
        <el-table-column prop="merchantNo" label="商户号" min-width="110" />
        <el-table-column label="收款金额" min-width="130" align="right">
          <template #default="{ row }">
            <span class="num">{{ amount(row.amountMinor, row.currency) }} {{ currencyText(row.currency) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="折美元" min-width="110" align="right">
          <template #default="{ row }">
            <span class="num">{{ amount(row.amountUsdMinor, 'USD') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="交易编码" min-width="160">
          <template #default="{ row }">
            <div class="code">{{ row.tradeCode }}</div>
            <div class="muted small">{{ tradeCodeText(row.tradeCode) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="申报方式" width="100">
          <template #default="{ row }">{{ row.declareType === 'AGENT' ? '间接申报' : '直接申报' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="时间" min-width="150">
          <template #default="{ row }">
            <div class="small">{{ time(row.submittedAt || row.createdAt) }}</div>
            <div v-if="row.acceptedAt" class="muted small">受理 {{ time(row.acceptedAt) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'PENDING'"
              v-perm="'declaration:submit'"
              link
              type="primary"
              :loading="acting === row.declarationNo"
              @click="submit(row)"
            >报送</el-button>
            <el-button
              v-else-if="row.status === 'SUBMITTED'"
              v-perm="'declaration:submit'"
              link
              type="primary"
              :loading="acting === row.declarationNo"
              @click="accept(row)"
            >受理</el-button>
            <span v-else class="muted small">—</span>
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
  </div>
</template>

<style scoped>
.sub {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--muted);
}

.stat-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.stat {
  padding: 14px 16px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 8px;
}

.lbl {
  font-size: 12px;
  color: var(--muted);
}

.val {
  margin-top: 6px;
  font-size: 22px;
  font-weight: 600;
  font-family: 'SF Mono', Consolas, monospace;
}

.warn {
  color: #b4791a;
}

.ok {
  color: var(--ok);
}

.mono {
  font-family: 'SF Mono', Consolas, monospace;
  font-size: 12px;
}

.code {
  font-family: 'SF Mono', Consolas, monospace;
}

.small {
  font-size: 12px;
}
</style>
