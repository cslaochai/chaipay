<script setup>
import { onMounted, reactive, ref } from 'vue'
import agentApi from '@/api/agentAdmin'
import { money, time } from '@/lib/format'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const agents = ref([])
const filter = reactive({ agentNo: '', status: '' })

const SETTLE_STATUS = {
  CALCULATED: { text: '待付款', type: 'warning' },
  PAID: { text: '已付款', type: 'success' }
}

async function loadAgents() {
  agents.value = await agentApi.agents()
}

async function load() {
  loading.value = true
  try {
    const res = await agentApi.settles({
      pageNum: page.value,
      pageSize: size.value,
      agentNo: filter.agentNo || undefined,
      status: filter.status || undefined
    })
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
  filter.agentNo = ''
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

function statusTag(s) {
  return SETTLE_STATUS[s] || { text: s, type: 'info' }
}

onMounted(async () => {
  await loadAgents()
  await load()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>代理结算</h2>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="代理">
            <el-select v-model="filter.agentNo" clearable filterable placeholder="全部代理" style="width: 230px" @change="search">
              <el-option v-for="a in agents" :key="a.agentNo" :label="`${a.agentName}（${a.agentNo}）`" :value="a.agentNo" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="filter.status" clearable placeholder="全部状态" style="width: 140px" @change="search">
              <el-option label="待付款" value="CALCULATED" />
              <el-option label="已付款" value="PAID" />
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
        <h3>结算单</h3>
        <span class="hint">共 {{ total }} 张</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column label="结算单号" min-width="180">
          <template #default="{ row }"><span class="mono">{{ row.settleNo }}</span></template>
        </el-table-column>
        <el-table-column label="代理" min-width="200">
          <template #default="{ row }">
            <div>{{ row.agentName || '-' }}</div>
            <div class="mono sub">{{ row.agentNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="结算周期" width="220">
          <template #default="{ row }">{{ row.periodStart }} 至 {{ row.periodEnd }}</template>
        </el-table-column>
        <el-table-column label="结算金额" width="160" align="right">
          <template #default="{ row }"><span class="num strong">{{ money(row.amountMinor, 'CNY') }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status).type">{{ statusTag(row.status).text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="付款时间" width="170">
          <template #default="{ row }"><span class="muted">{{ row.paidAt ? time(row.paidAt) : '—' }}</span></template>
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
  </div>
</template>

<style scoped>
.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 11px;
}

.sub {
  margin-top: 2px;
  color: #9bb0c2;
}

.strong {
  font-weight: 700;
}

.list-footer {
  display: flex;
  justify-content: flex-end;
  padding-top: 12px;
}
</style>
