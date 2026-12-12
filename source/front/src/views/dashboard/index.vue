<script setup>
import { ref, reactive, computed, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import api from '@/api'
import PaymentDetailDialog from '@/components/PaymentDetailDialog.vue'
import { hasPerm } from '@/lib/auth'
import { amount, percent, statusText, statusType, time, channelName, currencyText } from '@/lib/format'

/**
 * 运行总览。
 *
 * 口径按支付机构后台的首页来：今天做了多少、成功率怎样、有多少钱要还给商户、有什么要马上处理。
 * 技术指标（P95、错误码分布）在监控里看，不放这里；页面 60 秒静默刷新，不提供刷新按钮。
 *
 * 侧栏三块按岗位取舍：交易额人人可看；待结算只对结算/财务岗有意义（能去出款的人）；
 * 通道状态只对通道运维有意义。没有对应权限的角色不渲染那块，免得看一堆点不动的按钮。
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

/**
 * 首页交易额用平台本位币（USD）表达，避免拿 VND/IDR 这类大数字币种做门面。
 * 没有 USD 流水时退化为笔数最多的币种。
 */
const mainVolume = computed(() => {
  const list = data.value?.volumes || []
  if (!list.length) return null
  return list.find((v) => v.currency === 'USD')
    || list.slice().sort((a, b) => b.count - a.count)[0]
})

const channelRows = computed(() => (data.value?.channels || []).slice(0, 6))
const channelRest = computed(() => Math.max(0, (data.value?.channels || []).length - 6))

/** 侧栏分块按受众取舍：待结算是钱的事，只给能进结算页的人；通道状态是运行态势，
 *  值班的运营都要看到，只是「配置」入口按 channel:edit 收口。 */
const canViewSettlement = computed(() => hasPerm('settlement:view'))
const canRunSettlement = computed(() => hasPerm('settlement:run'))
const canEditChannel = computed(() => hasPerm('channel:edit'))
const canViewPayments = computed(() => hasPerm('payment:view'))
const canViewLedger = computed(() => hasPerm('ledger:view'))

/**
 * 币种明细只列前 6 个，剩下的给一行合计，避免侧栏被二十几种币种撑长。
 * 多币种之间金额不可比（VND 的「分」和 USD 的「分」不是一个量级），
 * 所以按笔数/户数排，不按金额排——金额大小只在本币种内有意义。
 */
function topRows(list) {
  const sorted = (list || []).slice().sort((a, b) => (b.count - a.count) || (b.amountMinor - a.amountMinor))
  return { rows: sorted.slice(0, 6), rest: sorted.slice(6) }
}

const volumeRows = computed(() => topRows(data.value?.volumes))
const payableRows = computed(() => topRows(data.value?.pendingPayables))

function restLabel(rest) {
  if (!rest.length) return ''
  return `另有 ${rest.length} 个币种`
}

/** 长单号只留头尾，完整值在 tooltip 里 */
function shortNo(no) {
  if (!no || no.length <= 15) return no || '-'
  return `${no.slice(0, 9)}…${no.slice(-5)}`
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
      hint: others > 0 ? `平台本位币口径 · 另有 ${others} 个结算币种` : '平台本位币口径'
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
      hint: `对账差异 ${d.reconOpenExceptions} · 结算卡待审 ${d.pendingSettleCards || 0}`,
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
        <h2>运行总览</h2>
        <p class="sub">数据更新于 {{ updatedAt || '—' }} · 60 秒自动刷新</p>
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
        <span class="muted">借方合计 = 贷方合计 · 今日退款 {{ data.refundedToday }} 笔已入账</span>
        <el-button v-if="canViewLedger" text type="primary" @click="router.push('/ledger')">查看账本</el-button>
      </div>

      <div class="cols" :class="{ single: !canViewPayments }">
        <div v-if="canViewPayments" class="panel">
          <div class="panel-title">
            <h3>最近交易</h3>
            <div class="title-side">
              <span class="side-hint">最近 10 笔</span>
              <el-button v-if="canViewPayments" text type="primary" @click="router.push('/payments')">全部交易</el-button>
            </div>
          </div>
          <el-table :data="data.recentIntents" size="small" class="recent">
            <el-table-column label="支付单号" width="140" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="font-mono">{{ shortNo(row.intentNo) }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="merchantName" label="商户" min-width="132" show-overflow-tooltip />
            <el-table-column label="金额" width="108" align="right">
              <template #default="{ row }">
                <span class="num">{{ amount(row.amountMinor, row.currency) }}</span>
                <span class="muted"> {{ currencyText(row.currency) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="72">
              <template #default="{ row }">
                <span class="st">
                  <i class="st-dot" :class="statusType(row.status)"></i>{{ statusText(row.status) }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="时间" width="74">
              <template #default="{ row }">
                <span class="muted">{{ time(row.createdAt).slice(11) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="48">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="payDialog.intentNo = row.intentNo; payDialog.open = true">详情</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <div class="side">
          <div class="panel">
            <div class="panel-title">
              <h3>各币种交易额</h3>
              <span class="side-hint">按笔数 · 前 6</span>
            </div>
            <div v-for="v in volumeRows.rows" :key="v.currency" class="vol-row">
              <span class="vol-cur">{{ v.currency }}</span>
              <span class="num vol-amt">{{ amount(v.amountMinor, v.currency) }}</span>
              <span class="muted vol-cnt">{{ v.count }} 笔</span>
            </div>
            <div v-if="volumeRows.rest.length" class="vol-more">{{ restLabel(volumeRows.rest) }}</div>
            <div v-if="!data.volumes.length" class="empty">今天还没有请款成功的交易</div>
          </div>

          <div v-if="canViewSettlement" class="panel">
            <div class="panel-title">
              <h3>待结算给商户</h3>
              <el-button v-if="canRunSettlement" text type="primary" @click="router.push('/settlement')">去结算</el-button>
              <span v-else class="side-hint">按户数 · 前 6</span>
            </div>
            <div v-for="p in payableRows.rows" :key="p.currency" class="vol-row">
              <span class="vol-cur">{{ p.currency }}</span>
              <span class="num vol-amt">{{ amount(p.amountMinor, p.currency) }}</span>
              <span class="muted vol-cnt">{{ p.count }} 户</span>
            </div>
            <div v-if="payableRows.rest.length" class="vol-more">{{ restLabel(payableRows.rest) }}</div>
            <div v-if="!data.pendingPayables.length" class="empty">没有待结算资金</div>
          </div>

          <div class="panel">
            <div class="panel-title">
              <h3>通道状态</h3>
              <el-button v-if="canEditChannel" text type="primary" @click="router.push('/channels')">配置</el-button>
              <span v-else class="side-hint">前 6 条</span>
            </div>
            <div v-for="c in channelRows" :key="c.code" class="ch-row">
              <div class="ch-main">
                <div class="ch-name">{{ channelName(c.code, c.name) }}</div>
                <div class="ch-meta">{{ c.code }} · 成功率 {{ percent(c.authRate) }} · {{ c.costBps }}bps</div>
              </div>
              <el-tag size="small" :type="c.circuitOpen ? 'danger' : statusType(c.status)">
                {{ c.circuitOpen ? '熔断' : (c.status === 'ACTIVE' ? '启用' : '停用') }}
              </el-tag>
            </div>
            <div v-if="channelRest" class="vol-more">另有 {{ channelRest }} 个通道</div>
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

.recent :deep(.cell) {
  white-space: nowrap;
  word-break: normal;
}

.st {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  white-space: nowrap;
}

.st-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #98a2b3;
}

.st-dot.success {
  background: var(--ok);
}

.st-dot.danger {
  background: var(--bad);
}

.st-dot.warning {
  background: #fdb022;
}

.st-dot.primary {
  background: var(--primary);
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
  gap: 12px;
  border-left: 4px solid var(--ok);
}

.ledger-strip .muted {
  flex: 1;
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

/* 没有交易查看权限的岗位（如系统运维）：不摆一张点不进详情的表，侧栏铺满一行 */
.cols.single {
  grid-template-columns: minmax(0, 1fr);
}

.cols.single .side {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
  align-items: start;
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

.title-side {
  display: flex;
  align-items: center;
  gap: 10px;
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