<script setup>
import { ref, reactive, onMounted, watch } from 'vue'
import api from '@/api'
import DetailDialog from '@/components/DetailDialog.vue'
import { PAGE_SIZES, DEFAULT_PAGE_SIZE } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { amount, time, accountLabel, currencyText, currencyFull } from '@/lib/format'

const trial = ref([])
const entries = ref([])
const loading = ref(false)
const refNo = ref('')
const querying = ref(false)

// 科目是服务端分页：几万个科目不能一次下发，筛选与翻页都交给后端
const accRows = ref([])
const accTotal = ref(0)
const accPage = ref(1)
const accSize = ref(DEFAULT_PAGE_SIZE)
const accKw = ref('')
const accType = ref('')
const accCurrency = ref('')
const accLoading = ref(false)

const { page: entPage, size: entSize, total: entTotal, rows: entRows } = usePager(entries)

const detail = reactive({ open: false, title: '详情', subject: '', subtitle: '', status: null, fields: [] })

function showTrial(row) {
  detail.title = '试算平衡详情'
  detail.subject = currencyFull(row.currency)
  detail.subtitle = row.balanced ? '借贷平衡' : '存在差额'
  detail.status = { text: row.balanced ? '平衡' : '不平', type: row.balanced ? 'success' : 'danger' }
  detail.fields = [
    { label: '币种', value: currencyFull(row.currency) },
    { label: '借方合计', value: amount(row.debitTotalMinor, row.currency), mono: true },
    { label: '贷方合计', value: amount(row.creditTotalMinor, row.currency), mono: true },
    { label: '差额', value: amount(row.diffMinor, row.currency), mono: true, strong: true },
    { label: '结论', value: row.balanced ? '平衡' : '不平' }
  ]
  detail.open = true
}

function showAccount(row) {
  detail.title = '账户余额详情'
  detail.subject = row.accountNo
  detail.subtitle = accountLabel(row.name)
  detail.status = { text: row.type === 'ASSET' ? '资产' : row.type === 'LIABILITY' ? '负债' : '收入', type: 'info' }
  detail.fields = [
    { label: '账户号', value: row.accountNo, mono: true },
    { label: '账户名', value: accountLabel(row.name) },
    { label: '类型', value: row.type },
    { label: '币种', value: currencyFull(row.currency) },
    { label: '余额', value: amount(row.balanceMinor, row.currency), mono: true, strong: true },
    { label: '方向', value: row.type === 'ASSET' ? '资产（借余）' : row.type === 'LIABILITY' ? '负债（贷余）' : '收入（贷余）' }
  ]
  detail.open = true
}

function showEntry(row) {
  detail.title = '分录详情'
  detail.subject = row.txnId
  detail.subtitle = `${row.direction === 'DEBIT' ? '借方' : '贷方'} · ${currencyFull(row.currency)}`
  detail.status = { text: row.direction === 'DEBIT' ? '借' : '贷', type: row.direction === 'DEBIT' ? 'warning' : 'success' }
  detail.fields = [
    { label: '凭证号', value: row.txnId, mono: true },
    { label: '账户', value: accountLabel(row.accountName) },
    { label: '方向', value: row.direction === 'DEBIT' ? '借' : '贷' },
    { label: '金额', value: amount(row.amountMinor, row.currency), mono: true, strong: true },
    { label: '币种', value: currencyFull(row.currency) },
    { label: '摘要', value: row.remark },
    { label: '时间', value: time(row.createdAt) }
  ]
  detail.open = true
}

async function load() {
  loading.value = true
  try {
    trial.value = await api.trialBalance()
    await loadAccounts()
  } finally {
    loading.value = false
  }
}

async function loadAccounts() {
  accLoading.value = true
  try {
    const res = await api.accounts({
      page: accPage.value,
      size: accSize.value,
      keyword: accKw.value || undefined,
      type: accType.value || undefined,
      currency: accCurrency.value || undefined
    })
    accRows.value = res.rows || []
    accTotal.value = Number(res.total || 0)
  } finally {
    accLoading.value = false
  }
}

function searchAccounts() {
  accPage.value = 1
  loadAccounts()
}

function resetAccounts() {
  accKw.value = ''
  accType.value = ''
  accCurrency.value = ''
  accPage.value = 1
  loadAccounts()
}

watch([accPage, accSize], (next, prev) => {
  if (next[1] !== prev[1]) accPage.value = 1
  loadAccounts()
})

async function searchEntries() {
  if (!refNo.value) {
    entries.value = []
    return
  }
  querying.value = true
  try {
    entries.value = await api.entries({ refNo: refNo.value })
    entPage.value = 1
  } finally {
    querying.value = false
  }
}

function resetEntries() {
  refNo.value = ''
  entries.value = []
  entPage.value = 1
}

function sum(list, key) {
  return list.reduce((s, x) => s + Number(x[key] || 0), 0)
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>账本</h2>
      </div>
      <div class="toolbar"><el-button :loading="loading" @click="load">刷新</el-button></div>
    </div>

    <el-card class="table-card mb-3" shadow="never">
      <div class="card-head">
        <h3>试算平衡</h3>
      </div>
      <el-table :data="trial" size="small" stripe>
        <el-table-column label="币种" width="100">
          <template #default="{ row }">
            <el-tooltip :content="row.currency" placement="top">
              <span>{{ currencyText(row.currency) }}</span>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="借方合计" align="right" min-width="160">
          <template #default="{ row }"><span class="num">{{ amount(row.debitTotalMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="贷方合计" align="right" min-width="160">
          <template #default="{ row }"><span class="num">{{ amount(row.creditTotalMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="差额" align="right" width="140">
          <template #default="{ row }">
            <span class="num" :class="row.diffMinor === 0 ? '' : 'bad'">{{ amount(row.diffMinor, row.currency) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结论" width="120">
          <template #default="{ row }">
            <span :class="row.balanced ? 'balance-ok' : 'balance-bad'">{{ row.balanced ? '平衡' : '不平' }}</span>
          </template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="80">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="showTrial(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card class="table-card mb-3" shadow="never">
      <div class="card-head">
        <h3>账户余额</h3>
        <span class="hint">共 {{ accTotal }} 个账户</span>
      </div>
      <div class="query-row" style="margin-bottom: 8px">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="科目">
            <el-input v-model="accKw" clearable placeholder="科目号 / 名称" style="width: 240px" @keyup.enter="searchAccounts" />
          </el-form-item>
          <el-form-item label="类型">
            <el-select v-model="accType" clearable placeholder="全部" style="width: 120px">
              <el-option label="资产" value="ASSET" />
              <el-option label="负债" value="LIABILITY" />
              <el-option label="收入" value="REVENUE" />
              <el-option label="费用" value="EXPENSE" />
            </el-select>
          </el-form-item>
          <el-form-item label="币种">
            <el-input v-model="accCurrency" clearable placeholder="USD" style="width: 100px" @keyup.enter="searchAccounts" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="accLoading" @click="searchAccounts">查询</el-button>
            <el-button @click="resetAccounts">重置</el-button>
          </el-form-item>
        </el-form>
      </div>
      <el-table v-loading="accLoading" :data="accRows" size="small" stripe>
        <el-table-column class-name="font-mono" prop="accountNo" label="账户号" min-width="230" />
        <el-table-column prop="name" label="账户名" min-width="180">
          <template #default="{ row }">{{ accountLabel(row.name) }}</template>
        </el-table-column>
        <el-table-column prop="type" label="类型" width="120" />
        <el-table-column label="币种" width="100">
          <template #default="{ row }">
            <el-tooltip :content="row.currency" placement="top">
              <span>{{ currencyText(row.currency) }}</span>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="余额" align="right" width="170">
          <template #default="{ row }"><span class="num">{{ amount(row.balanceMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="方向" width="110">
          <template #default="{ row }">
            <span class="muted">{{ row.type === 'ASSET' ? '资产（借余）' : row.type === 'LIABILITY' ? '负债（贷余）' : '收入（贷余）' }}</span>
          </template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="80">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="showAccount(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="list-footer">
        <el-pagination
          v-model:current-page="accPage"
          v-model:page-size="accSize"
          :page-sizes="PAGE_SIZES"
          :total="accTotal"
          background
          layout="total, sizes, prev, pager, next, jumper"
        />
      </div>
    </el-card>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="交易单号">
            <el-input v-model="refNo" clearable placeholder="intentNo" style="width: 420px" @keyup.enter="searchEntries" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="querying" @click="searchEntries">查询</el-button>
            <el-button @click="resetEntries">重置</el-button>
          </el-form-item>
        </el-form>
      </div>
    </el-card>

    <el-card class="table-card" shadow="never">
      <div class="card-head">
        <h3>分录明细</h3>
        <span v-if="entries.length" class="hint">
          共 {{ entries.length }} 条，借贷合计
          {{ amount(sum(entries.filter(e => e.direction === 'DEBIT'), 'amountMinor'), entries[0]?.currency) }} /
          {{ amount(sum(entries.filter(e => e.direction === 'CREDIT'), 'amountMinor'), entries[0]?.currency) }}
        </span>
      </div>
      <el-table :data="entRows" size="small" stripe>
        <el-table-column class-name="font-mono" prop="txnId" label="凭证号" min-width="180" />
        <el-table-column prop="accountName" label="账户" min-width="190">
          <template #default="{ row }">{{ accountLabel(row.accountName) }}</template>
        </el-table-column>
        <el-table-column label="方向" width="70">
          <template #default="{ row }">
            <el-tag size="small" :type="row.direction === 'DEBIT' ? 'warning' : 'success'">
              {{ row.direction === 'DEBIT' ? '借' : '贷' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="150" align="right">
          <template #default="{ row }"><span class="num">{{ amount(row.amountMinor, row.currency) }} {{ currencyText(row.currency) }}</span></template>
        </el-table-column>
        <el-table-column prop="remark" label="摘要" min-width="150" />
        <el-table-column label="时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="80">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="showEntry(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="list-footer">
        <el-pagination
          v-model:current-page="entPage"
          v-model:page-size="entSize"
          :page-sizes="PAGE_SIZES"
          :total="entTotal"
          background
          layout="total, sizes, prev, pager, next, jumper"
        />
      </div>
    </el-card>

    <DetailDialog
      v-model="detail.open"
      :title="detail.title"
      :subject="detail.subject"
      :subtitle="detail.subtitle"
      :status="detail.status"
      :fields="detail.fields"
      width="580px"
    />
  </div>
</template>

<style scoped>
.bad {
  color: var(--bad);
}
</style>

