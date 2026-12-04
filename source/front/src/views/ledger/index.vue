<script setup>
import { ref, onMounted } from 'vue'
import api from '@/api'
import { amount, time } from '@/lib/format'

const trial = ref([])
const accounts = ref([])
const entries = ref([])
const loading = ref(false)
const refNo = ref('')
const querying = ref(false)

async function load() {
  loading.value = true
  try {
    trial.value = await api.trialBalance()
    accounts.value = await api.accounts()
  } finally {
    loading.value = false
  }
}

async function searchEntries() {
  if (!refNo.value) {
    entries.value = []
    return
  }
  querying.value = true
  try {
    entries.value = await api.entries({ refNo: refNo.value })
  } finally {
    querying.value = false
  }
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
        <div class="sub">双分录、只追加不修改；余额由分录汇总得出，不维护可变余额字段</div>
      </div>
      <div class="toolbar"><el-button :loading="loading" @click="load">刷新</el-button></div>
    </div>

    <div class="panel">
      <div class="panel-title"><h3>试算平衡</h3><span class="hint">每个币种 借 = 贷</span></div>
      <el-table :data="trial" size="small">
        <el-table-column prop="currency" label="币种" width="100" />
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
      </el-table>
    </div>

    <div class="panel">
      <div class="panel-title"><h3>账户余额</h3><span class="hint">应收 / 应付 / 备付金 / 收入，共 {{ accounts.length }} 个账户</span></div>
      <el-table :data="accounts" size="small" max-height="360">
        <el-table-column prop="accountNo" label="账户号" min-width="230" />
        <el-table-column prop="name" label="账户名" min-width="180" />
        <el-table-column prop="type" label="类型" width="120" />
        <el-table-column prop="currency" label="币种" width="80" />
        <el-table-column label="余额" align="right" width="170">
          <template #default="{ row }"><span class="num">{{ amount(row.balanceMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="方向" width="110">
          <template #default="{ row }">
            <span class="muted">{{ row.type === 'ASSET' ? '资产（借余）' : row.type === 'LIABILITY' ? '负债（贷余）' : '收入（贷余）' }}</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="panel">
      <div class="panel-title"><h3>分录明细</h3></div>
      <div class="toolbar">
        <el-input v-model="refNo" placeholder="输入 intentNo 查这笔交易的全部分录" style="width: 420px" clearable />
        <el-button :loading="querying" @click="searchEntries">查询</el-button>
        <span class="hint" v-if="entries.length">共 {{ entries.length }} 条，借贷合计 {{ amount(sum(entries.filter(e => e.direction === 'DEBIT'), 'amountMinor'), entries[0]?.currency) }} / {{ amount(sum(entries.filter(e => e.direction === 'CREDIT'), 'amountMinor'), entries[0]?.currency) }}</span>
      </div>
      <el-table :data="entries" size="small" style="margin-top: 10px" max-height="420">
        <el-table-column prop="txnId" label="凭证号" min-width="180" />
        <el-table-column prop="accountName" label="账户" min-width="190" />
        <el-table-column label="方向" width="70">
          <template #default="{ row }">
            <el-tag size="small" :type="row.direction === 'DEBIT' ? 'warning' : 'success'">
              {{ row.direction === 'DEBIT' ? '借' : '贷' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="150" align="right">
          <template #default="{ row }"><span class="num">{{ amount(row.amountMinor, row.currency) }} {{ row.currency }}</span></template>
        </el-table-column>
        <el-table-column prop="remark" label="摘要" min-width="150" />
        <el-table-column label="时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
      </el-table>
      <div v-if="!entries.length" class="hint">输入 intentNo 后查询，能看到捕获、清算、退款、拒付各阶段的完整分录</div>
    </div>
  </div>
</template>

<style scoped>
.bad {
  color: var(--bad);
}
</style>

