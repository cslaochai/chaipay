<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import agentApi from '@/api/agentAdmin'
import { money, time } from '@/lib/format'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const agents = ref([])
const filter = reactive({ agentNo: '', status: '' })

const COMMISSION_STATUS = { PENDING: { text: '待结算', type: 'warning' }, SETTLED: { text: '已结算', type: 'success' } }

/** 选中代理就显示该代理概况，不选就显示全部代理合计 */
const scope = computed(() => {
  const list = filter.agentNo ? agents.value.filter(a => a.agentNo === filter.agentNo) : agents.value
  return {
    agents: list.length,
    merchants: list.reduce((s, a) => s + Number(a.merchantCount || 0), 0),
    commission: list.reduce((s, a) => s + Number(a.commissionMinor || 0), 0),
    pending: list.reduce((s, a) => s + Number(a.pendingMinor || 0), 0),
    balance: list.reduce((s, a) => s + Number(a.balanceMinor || 0), 0)
  }
})

async function loadAgents() {
  agents.value = await agentApi.agents()
}

async function load() {
  loading.value = true
  try {
    const res = await agentApi.commissions({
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
  return COMMISSION_STATUS[s] || { text: s, type: 'info' }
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
        <h2>分佣明细</h2>
      </div>
    </div>

    <div class="summary">
      <div class="s-item">
        <div class="lbl">代理数</div>
        <div class="val">{{ scope.agents }}</div>
      </div>
      <div class="s-item">
        <div class="lbl">名下商户</div>
        <div class="val">{{ scope.merchants }}</div>
      </div>
      <div class="s-item">
        <div class="lbl">累计分佣</div>
        <div class="val">{{ money(scope.commission, 'CNY') }}</div>
      </div>
      <div class="s-item warn">
        <div class="lbl">待结分佣</div>
        <div class="val">{{ money(scope.pending, 'CNY') }}</div>
      </div>
      <div class="s-item ok">
        <div class="lbl">可提现余额</div>
        <div class="val">{{ money(scope.balance, 'CNY') }}</div>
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
              <el-option label="待结算" value="PENDING" />
              <el-option label="已结算" value="SETTLED" />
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
        <h3>分佣流水</h3>
        <span class="hint">共 {{ total }} 条</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column label="分佣单号" min-width="180">
          <template #default="{ row }"><span class="mono">{{ row.commissionNo }}</span></template>
        </el-table-column>
        <el-table-column label="业务日期" width="120" prop="bizDate" />
        <el-table-column label="代理" min-width="170">
          <template #default="{ row }">
            <div>{{ row.agentName || '-' }}</div>
            <div class="mono sub">{{ row.agentNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="商户" min-width="200">
          <template #default="{ row }">
            <div>{{ row.merchantName || '-' }}</div>
            <div class="mono sub">{{ row.merchantNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="计佣基数" width="150" align="right">
          <template #default="{ row }"><span class="num">{{ money(row.baseMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="分佣金额" width="140" align="right">
          <template #default="{ row }"><span class="num strong">{{ money(row.commissionMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTag(row.status).type">{{ statusTag(row.status).text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="入账时间" width="170">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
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
.summary {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
  margin-bottom: 12px;
}

.s-item {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 12px 14px;
}

.s-item .lbl {
  font-size: 12px;
  color: var(--muted);
}

.s-item .val {
  margin-top: 4px;
  font-size: 18px;
  font-weight: 700;
  font-family: 'SF Mono', Consolas, monospace;
}

.s-item.warn .val {
  color: var(--warn);
}

.s-item.ok .val {
  color: var(--ok);
}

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
