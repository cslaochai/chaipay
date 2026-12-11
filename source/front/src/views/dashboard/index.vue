<script setup>
import { ref, reactive, computed, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import api from '@/api'
import PaymentDetailDialog from '@/components/PaymentDetailDialog.vue'
import { amount, percent, statusText, statusType, time, channelName, currencyText, intentTail } from '@/lib/format'

const router = useRouter()
const payDialog = reactive({ open: false, intentNo: '' })
const data = ref(null)
const loading = ref(false)
const autoRefresh = ref(true)
let timer = null

const kpis = computed(() => {
  const d = data.value
  if (!d) return []
  return [
    { label: '今日捕获笔数', value: d.capturedCountToday },
    { label: '授权成功率', value: percent(d.successRate) },
    { label: '超时未知待查', value: d.pendingUnknown, warn: d.pendingUnknown > 0 },
    { label: '对账未结差异', value: d.reconOpenExceptions, warn: d.reconOpenExceptions > 0 }
  ]
})

async function load() {
  loading.value = true
  try {
    data.value = await api.dashboard()
  } finally {
    loading.value = false
  }
}

function schedule() {
  if (timer) clearInterval(timer)
  if (autoRefresh.value) {
    timer = setInterval(load, 20000)
  }
}

onMounted(() => {
  load()
  schedule()
})
onUnmounted(() => timer && clearInterval(timer))
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>运行总览</h2>
      </div>
      <div class="toolbar">
        <el-switch v-model="autoRefresh" active-text="20s 自动刷新" @change="schedule" />
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>
    </div>

    <el-skeleton v-if="!data" :rows="6" animated />

    <template v-else>
      <div class="kpis">
        <div v-for="k in kpis" :key="k.label" class="kpi panel" :class="{ warn: k.warn }">
          <div class="kpi-label">{{ k.label }}</div>
          <div class="kpi-value">{{ k.value }}</div>
        </div>
      </div>

      <div class="ledger-strip panel" :class="data.ledgerBalanced ? 'ok' : 'bad'">
        <strong>{{ data.ledgerBalanced ? '账本试算平衡' : '账本不平，需立即排查' }}</strong>
        <el-button text type="primary" @click="router.push('/ledger')">查看账本</el-button>
      </div>

      <div class="cols">
        <div class="panel">
          <div class="panel-title">
            <h3>最近交易</h3>
            <el-button text type="primary" @click="router.push('/payments')">全部交易</el-button>
          </div>
          <el-table :data="data.recentIntents" size="small">
            <el-table-column label="支付单号" min-width="150">
              <template #default="{ row }">
                <el-tooltip :content="row.intentNo" placement="top">
                  <span class="font-mono">{{ intentTail(row.intentNo) }}</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column prop="merchantName" label="商户" min-width="130" />
            <el-table-column label="金额" width="150" align="right">
              <template #default="{ row }">
                <span class="num">{{ amount(row.amountMinor, row.currency) }}</span>
                <span class="muted"> {{ currencyText(row.currency) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="通道" width="150">
              <template #default="{ row }">
                <span>{{ row.channelCode ? channelName(row.channelCode) : '-' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="160">
              <template #default="{ row }">
                <span class="muted">{{ time(row.createdAt) }}</span>
              </template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="80">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="payDialog.intentNo = row.intentNo; payDialog.open = true">详情</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <div class="side">
          <div class="panel">
            <div class="panel-title"><h3>交易量（按币种）</h3></div>
            <div v-for="v in data.volumes" :key="v.currency" class="vol-row">
              <span class="vol-cur">{{ currencyText(v.currency) }}</span>
              <span class="num vol-amt">{{ amount(v.amountMinor, v.currency) }}</span>
              <span class="muted vol-cnt">{{ v.count }} 笔</span>
            </div>
          </div>

          <div class="panel">
            <div class="panel-title">
              <h3>通道状态</h3>
              <el-button text type="primary" @click="router.push('/channels')">配置</el-button>
            </div>
            <div v-for="c in data.channels" :key="c.code" class="ch-row">
              <div class="ch-main">
                <div class="ch-name">{{ channelName(c.code, c.name) }}</div>
                <div class="ch-meta">{{ c.code }} · 成功率 {{ percent(c.authRate) }} · {{ c.costBps }}bps</div>
              </div>
              <el-tag size="small" :type="c.circuitOpen ? 'danger' : statusType(c.status)">
                {{ c.circuitOpen ? '熔断' : (c.status === 'ACTIVE' ? '启用' : '停用') }}
              </el-tag>
            </div>
          </div>
        </div>
      </div>
    </template>

    <PaymentDetailDialog v-model="payDialog.open" :intent-no="payDialog.intentNo" @changed="load" />
  </div>
</template>

<style scoped>
.kpis {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}

.kpi {
  padding: 16px 18px;
}

.kpi.warn {
  border-color: #fdb022;
  background: #fffbf0;
}

.kpi-label {
  color: var(--muted);
  font-size: 12px;
}

.kpi-value {
  font-size: 26px;
  font-weight: 700;
  margin-top: 6px;
  font-family: 'SF Mono', Consolas, monospace;
}

.ledger-strip {
  margin-top: 16px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-left: 4px solid var(--ok);
}

.ledger-strip.bad {
  border-left-color: var(--bad);
}

.cols {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(0, 1fr);
  gap: 16px;
  margin-top: 16px;
}

.side {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.side .panel + .panel {
  margin-top: 0;
}

.vol-row {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding: 8px 0;
  border-bottom: 1px dashed var(--line);
}

.vol-row:last-child {
  border-bottom: none;
}

.vol-cur {
  width: 80px;
  font-weight: 600;
  white-space: nowrap;
}

.vol-amt {
  flex: 1;
}

.vol-cnt {
  font-size: 12px;
}

.ch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 9px 0;
  border-bottom: 1px dashed var(--line);
}

.ch-row:last-child {
  border-bottom: none;
}

.ch-name {
  font-size: 13px;
}

.ch-meta {
  font-size: 11px;
  color: var(--muted);
  margin-top: 2px;
}
</style>

