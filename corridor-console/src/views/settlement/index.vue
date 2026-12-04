<script setup>
import { ref, reactive, onMounted } from 'vue'
import api from '@/api'
import { amount, statusText, statusType, time } from '@/lib/format'

const batches = ref([])
const loading = ref(false)
const running = ref(false)
const drawer = reactive({ open: false, loading: false, batch: null, items: [] })

async function load() {
  loading.value = true
  try {
    batches.value = await api.settlements()
  } finally {
    loading.value = false
  }
}

async function run() {
  running.value = true
  try {
    await api.runSettlement()
    await load()
  } finally {
    running.value = false
  }
}

function sum(list, key) {
  return list.reduce((s, x) => s + Number(x[key] || 0), 0)
}

async function openBatch(batch) {
  drawer.open = true
  drawer.batch = batch
  drawer.items = []
  drawer.loading = true
  try {
    drawer.items = await api.settlementItems(batch.batchNo)
  } finally {
    drawer.loading = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>清算</h2>
        <div class="sub">按渠道 + 结算币种出批次，净额 = 交易总额 - 渠道成本，批次号一天一渠道一币种</div>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button type="primary" :loading="running" @click="run">跑一次清算</el-button>
      </div>
    </div>

    <div class="panel">
      <el-table v-loading="loading" :data="batches" size="small" @row-click="openBatch">
        <el-table-column prop="batchNo" label="批次号" min-width="230" />
        <el-table-column prop="channelName" label="渠道" min-width="150" />
        <el-table-column prop="settleDate" label="结算日" width="110" />
        <el-table-column label="币种" width="80">
          <template #default="{ row }">{{ row.currency }}</template>
        </el-table-column>
        <el-table-column label="交易总额" width="160" align="right">
          <template #default="{ row }"><span class="num">{{ amount(row.grossMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="渠道成本" width="140" align="right">
          <template #default="{ row }"><span class="num muted">{{ amount(row.channelCostMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="净额" width="160" align="right">
          <template #default="{ row }"><span class="num strong">{{ amount(row.netMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column prop="itemCount" label="笔数" width="80" align="center" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="生成时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
      </el-table>
    </div>

    <el-drawer v-model="drawer.open" size="52%" :with-header="false">
      <div v-if="drawer.batch" class="drawer-body">
        <div class="drawer-head">
          <div>
            <div class="drawer-title">{{ drawer.batch.batchNo }}</div>
            <div class="muted">{{ drawer.batch.channelName }} · {{ drawer.batch.settleDate }} · {{ drawer.batch.currency }}</div>
          </div>
          <el-tag :type="statusType(drawer.batch.status)" effect="dark">{{ statusText(drawer.batch.status) }}</el-tag>
        </div>

        <div class="summary">
          <div>
            <div class="lbl">交易总额</div>
            <div class="val">{{ amount(drawer.batch.grossMinor, drawer.batch.currency) }}</div>
          </div>
          <div>
            <div class="lbl">渠道成本</div>
            <div class="val">{{ amount(drawer.batch.channelCostMinor, drawer.batch.currency) }}</div>
          </div>
          <div>
            <div class="lbl">打款净额</div>
            <div class="val accent">{{ amount(drawer.batch.netMinor, drawer.batch.currency) }}</div>
          </div>
        </div>

        <el-skeleton v-if="drawer.loading" :rows="5" animated />
        <el-table v-else :data="drawer.items" size="small">
          <el-table-column prop="intentNo" label="intentNo" min-width="190" />
          <el-table-column prop="attemptNo" label="attemptNo" min-width="190" />
          <el-table-column label="交易额" width="140" align="right">
            <template #default="{ row }">
              <span class="num">{{ amount(row.grossMinor, drawer.batch.currency) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="渠道成本" width="120" align="right">
            <template #default="{ row }">
              <span class="num muted">{{ amount(row.channelCostMinor, drawer.batch.currency) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="净额" width="130" align="right">
            <template #default="{ row }">
              <span class="num strong">{{ amount(row.netMinor, drawer.batch.currency) }}</span>
            </template>
          </el-table-column>
        </el-table>

        <div class="hint" style="margin-top: 10px">
          明细合计 {{ amount(sum(drawer.items, 'netMinor'), drawer.batch.currency) }}，
          与批次净额 {{ amount(drawer.batch.netMinor, drawer.batch.currency) }} 应完全一致。
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.drawer-body {
  padding: 4px 24px 32px;
}

.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 0 14px;
}

.drawer-title {
  font-family: 'SF Mono', Consolas, monospace;
  font-size: 17px;
  font-weight: 700;
}

.summary {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  margin-bottom: 16px;
  padding: 14px 16px;
  background: #fbfcfe;
  border: 1px solid var(--line);
  border-radius: 8px;
}

.lbl {
  font-size: 12px;
  color: var(--muted);
}

.val {
  font-family: 'SF Mono', Consolas, monospace;
  font-weight: 600;
  margin-top: 4px;
}

.accent {
  color: var(--brand);
}

.strong {
  font-weight: 700;
}
</style>

