<script setup>
import { ref, reactive, computed, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import api from '@/api'
import PaymentDetailDialog from '@/components/PaymentDetailDialog.vue'
import { amount, percent, statusText, statusType, time, channelName, currencyText } from '@/lib/format'

/**
 * 平台经营总览。
 *
 * 口径按支付机构后台的首页来：今天做了多少、成功率怎样、有多少钱要还给商户、有什么要马上处理。
 * 技术指标（P95、错误码分布）在监控里看，不放这里；页面 60 秒静默刷新，不提供刷新按钮。
 */
const router = useRouter()
const payDialog = reactive({ open: false, intentNo: '' })
const data = ref(null)
const loading = ref(false)
const updatedAt = ref('')
let timer = null

/**
 * 待办只算「需要人去点一下」的：对账差异 + 待审结算卡。
 * 超时未知是监控指标，量大但不一定逐笔处理，放在提示里，不撑大数字。
 */
const todo = computed(() => {
  const d = data.value
  if (!d) return 0
  return (d.reconOpenExceptions || 0) + (d.pendingSettleCards || 0)
})

const mainVolume = computed(() => {
  const list = data.value?.volumes || []
  return list.slice().sort((a, b) => b.amountMinor - a.amountMinor)[0] || null
})

/** 币种明细只列金额最大的 6 个，剩下的给一行合计，避免侧栏被二十几种币种撑长 */
function topRows(list) {
  const sorted = (list || []).slice().sort((a, b) => b.amountMinor - a.amountMinor)
  return { rows: sorted.slice(0, 6), rest: sorted.slice(6) }
}

const volumeRows = computed(() => topRows(data.value?.volumes))
const payableRows = computed(() => topRows(data.value?.pendingPayables))

function restLabel(rest) {
  if (!rest.length) return ''
  return `另有 ${rest.length} 个币种`
}

const kpis = computed(() => {
  const d = data.value
  if (!d) return []
  const others = (d.volumes || []).length - 1
  return [
    {
      label: '今日交易额',
      value: mainVolume.value ? amount(mainVolume.value.amountMinor, mainVolume.value.currency) : '0.00',
      unit: mainVolume.value?.currency || '',
      hint: others > 0 ? `另有 ${others} 个结算币种，见右侧明细` : '按结算币种统计'
    },
    {
      label: '今日交易笔数',
      value: d.capturedCountToday,
      unit: '笔',
      hint: `今日发起 ${d.attemptCountToday} 次`
    },
    {
      label: '授权成功率',
      value: percent(d.successRate),
      unit: '',
      hint: '按今日通道尝试计算'
    },
    {
      label: '待处理事项',
      value: todo.value,
      unit: '件',
      hint: `对账差异 ${d.reconOpenExceptions} · 结算卡待审 ${d.pendingSettleCards || 0} · 今日超时未知 ${d.pendingUnknown}`,
      warn: todo.value > 0
    }
  ]
})

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    data.value = await api.dashboard()
    updatedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  load()
  timer = setInterval(() => load(true), 60000)
})
onUnmounted(() => timer && clearInterval(timer))
</script>

<template>
  <div v-loading="loading" class="page">
    <div class="page-head">
      <div>
        <h2>经营总览</h2>
        <p class="sub">平台运营视角 · 数据更新于 {{ updatedAt || '—' }}（自动）</p>
      </div>
    </div>

    <el-skeleton v-if="!data" :rows="6" animated />

    <template v-else>
      <div class="kpis">
        <div v-for="k in kpis" :key="k.label" class="kpi panel" :class="{ warn: k.warn }">
          <div class="kpi-label">{{ k.label }}</div>
          <div class="kpi-value">
            {{ k.value }}<span v-if="k.unit" class="kpi-unit">{{ k.unit }}</span>
          </div>
          <div class="kpi-hint">{{ k.hint }}</div>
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
            <el-table-column label="支付单号" min-width="210">
              <template #default="{ row }">
                <span class="font-mono">{{ row.intentNo }}</span>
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
            <div class="panel-title">
              <h3>今日销售额</h3>
              <span class="side-hint">按结算币种</span>
            </div>
            <div v-for="v in volumeRows.rows" :key="v.currency" class="vol-row">
              <span class="vol-cur">{{ v.currency }}</span>
              <span class="num vol-amt">{{ amount(v.amountMinor, v.currency) }}</span>
              <span class="muted vol-cnt">{{ v.count }} 笔</span>
            </div>
            <div v-if="volumeRows.rest.length" class="vol-more">{{ restLabel(volumeRows.rest) }}</div>
            <div v-if="!data.volumes.length" class="empty">今天还没有请款成功的交易</div>
          </div>

          <div class="panel">
            <div class="panel-title">
              <h3>待结算给商户</h3>
              <el-button text type="primary" @click="router.push('/settlement')">去结算</el-button>
            </div>
            <div v-for="p in payableRows.rows" :key="p.currency" class="vol-row">
              <span class="vol-cur">{{ p.currency }}</span>
              <span class="num vol-amt">{{ amount(p.amountMinor, p.currency) }}</span>
            </div>
            <div v-if="payableRows.rest.length" class="vol-more">{{ restLabel(payableRows.rest) }}</div>
            <div v-if="!data.pendingPayables.length" class="empty">没有待结算资金</div>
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
:deep(.el-table .cell) {
  white-space: normal;
  word-break: break-all;
}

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
  font-size: 24px;
  font-weight: 700;
  margin-top: 6px;
  line-height: 1.25;
  word-break: break-all;
}

.kpi-unit {
  margin-left: 4px;
  font-size: 12px;
  font-weight: 500;
  color: var(--muted);
}

.kpi-hint {
  margin-top: 6px;
  font-size: 11.5px;
  color: var(--muted);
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

.side-hint {
  font-size: 12px;
  color: var(--muted);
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
  width: 56px;
  font-weight: 600;
  white-space: nowrap;
}

.vol-amt {
  flex: 1;
}

.vol-cnt {
  font-size: 12px;
}

.vol-more {
  padding-top: 8px;
  font-size: 12px;
  color: var(--muted);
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

.empty {
  padding: 16px 0;
  text-align: center;
  color: var(--muted);
  font-size: 12.5px;
}
</style>