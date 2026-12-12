<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import mchApi from '@/api/mch'
import { amount, channelName, money, statusText, statusType, time } from '@/lib/format'

/**
 * 商户账户总览。
 *
 * 口径对齐主流支付机构的商户首页：先看今天卖了多少，再看钱在哪，最后看有没有要处理的事。
 * 页面自己轮询（60 秒），不提供刷新按钮——运营类首页的价值就是不用管它。
 */
const loading = ref(true)
const data = ref(null)
const updatedAt = ref('')
let timer = null

const currency = computed(() => data.value?.currency || '')

const kpis = computed(() => {
  const d = data.value
  if (!d) return []
  return [
    { label: '今日销售额', value: amount(d.todayAmountMinor, d.currency), unit: d.currency, hint: '已请款口径' },
    { label: '今日交易笔数', value: d.todayCount, unit: '笔', hint: `失败 ${d.todayFailedCount} 笔` },
    {
      label: '授权成功率',
      value: (d.successRate * 100).toFixed(1),
      unit: '%',
      hint: '按今日终态单计算',
      tone: d.successRate >= 0.85 ? 'ok' : d.successRate >= 0.7 ? 'warn' : 'bad'
    },
    { label: '待结算', value: amount(d.pendingSettleMinor, d.currency), unit: d.currency, hint: '已收款未清算' }
  ]
})

/** 趋势柱：高度按 14 天最大值归一，最大值那根占满绘图区 */
const peak = computed(() => Math.max(1, ...(data.value?.trend || []).map(p => p.amountMinor || 0)))

const bars = computed(() => (data.value?.trend || []).map(p => ({
  date: p.date,
  label: p.date.slice(5),
  count: p.count || 0,
  amountMinor: p.amountMinor || 0,
  height: Math.round(((p.amountMinor || 0) / peak.value) * 100),
  text: `${p.date} 销售额 ${money(p.amountMinor, currency.value)} / ${p.count || 0} 笔`
})))

async function load(silent = false) {
  if (!silent) loading.value = true
  try {
    data.value = await mchApi.overview()
    updatedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  load()
  timer = setInterval(() => load(true), 60000)
})

onBeforeUnmount(() => {
  clearInterval(timer)
})
</script>

<template>
  <div v-loading="loading" class="page mch-page">
    <div class="page-head">
      <div>
        <h2>{{ data?.merchantName || '账户总览' }}</h2>
        <p class="sub">
          <span class="mono">{{ data?.merchantNo || '-' }}</span>
          · 结算币种 {{ currency || '-' }}
          · 数据更新于 {{ updatedAt || '—' }}（自动）
        </p>
      </div>
    </div>

    <div class="kpi-grid">
      <div v-for="k in kpis" :key="k.label" class="kpi">
        <div class="kpi-label">{{ k.label }}</div>
        <div :class="['kpi-value', k.tone]">
          {{ k.value }}<span class="kpi-unit">{{ k.unit }}</span>
        </div>
        <div class="kpi-hint">{{ k.hint }}</div>
      </div>
    </div>

    <div class="panel">
      <div class="panel-title">
        <h3>资金分布</h3>
        <span class="hint">待结算是账上还欠你的，可用余额是结算账户里能动的</span>
      </div>
      <div class="fund-grid">
        <div class="fund">
          <span>可用余额</span>
          <b>{{ money(data?.availableMinor, currency) }}</b>
          <em>结算账户</em>
        </div>
        <div class="fund">
          <span>冻结金额</span>
          <b>{{ money(data?.frozenMinor, currency) }}</b>
          <em>提现在途 / 风控冻结</em>
        </div>
        <div class="fund">
          <span>待结算</span>
          <b>{{ money(data?.pendingSettleMinor, currency) }}</b>
          <em>已收款未清算</em>
        </div>
        <div class="fund">
          <span>累计已打款</span>
          <b>{{ money(data?.paidOutMinor, currency) }}</b>
          <em>已落到结算卡</em>
        </div>
      </div>
    </div>

    <div class="chart-panel panel">
      <div class="panel-title">
        <h3>近 14 天销售额</h3>
        <span class="hint">按请款日汇总，鼠标悬停看当天金额与笔数</span>
      </div>
      <div class="trend">
        <div v-for="b in bars" :key="b.date" class="trend-col" :title="b.text">
          <div class="trend-track">
            <div class="trend-bar" :class="{ zero: !b.amountMinor }" :style="{ height: b.height + '%' }" />
          </div>
          <div class="trend-label">{{ b.label }}</div>
        </div>
        <div v-if="!bars.length" class="empty">还没有交易</div>
      </div>
    </div>

    <div class="panel">
      <div class="panel-title">
        <h3>最近收款</h3>
        <router-link class="more" to="/mch/payments">查看全部</router-link>
      </div>
      <el-table :data="data?.recent || []" size="small" stripe>
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ time(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="商户订单号" min-width="180">
          <template #default="{ row }"><span class="mono">{{ row.orderNo }}</span></template>
        </el-table-column>
        <el-table-column label="金额" width="150" align="right">
          <template #default="{ row }">{{ money(row.amountMinor, row.currency) }}</template>
        </el-table-column>
        <el-table-column label="渠道" width="150">
          <template #default="{ row }">{{ channelName(row.channelCode) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!(data?.recent || []).length" class="empty">近 90 天还没有成功收款</div>
    </div>
  </div>
</template>

<style scoped>
.mch-page {
  max-width: 1280px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
  margin-bottom: 12px;
}

.kpi {
  background: #fff;
  border: 1px solid var(--his-card-border);
  border-radius: var(--his-radius);
  box-shadow: var(--his-shadow-sm);
  padding: 14px 18px;
}

.kpi-label {
  font-size: 12.5px;
  color: var(--his-muted);
}

.kpi-value {
  margin-top: 6px;
  font-size: 26px;
  font-weight: 600;
  color: #134b77;
  font-variant-numeric: tabular-nums;
  line-height: 1.2;
  word-break: break-all;
}

.kpi-value.ok {
  color: var(--his-ok);
}

.kpi-value.warn {
  color: var(--his-warn);
}

.kpi-value.bad {
  color: var(--his-bad);
}

.kpi-unit {
  margin-left: 4px;
  font-size: 12px;
  font-weight: 500;
  color: var(--his-muted);
}

.kpi-hint {
  margin-top: 6px;
  font-size: 11.5px;
  color: #93a9bc;
}

.fund-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 1px;
  background: var(--his-line);
  border: 1px solid var(--his-line);
  border-radius: 8px;
  overflow: hidden;
}

.fund {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 14px 16px;
  background: #fff;
}

.fund span {
  font-size: 12.5px;
  color: var(--his-muted);
}

.fund b {
  font-size: 18px;
  color: #134b77;
  font-variant-numeric: tabular-nums;
}

.fund em {
  font-style: normal;
  font-size: 11.5px;
  color: #93a9bc;
}

.chart-panel {
  margin-top: 12px;
}

.trend {
  display: flex;
  align-items: flex-end;
  gap: 4px;
  height: 220px;
  padding: 8px 4px 0;
  border-bottom: 1px solid var(--his-line);
}

.trend-col {
  flex: 1;
  height: 100%;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  align-items: center;
  gap: 6px;
  cursor: default;
}

.trend-track {
  width: 100%;
  flex: 1;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.trend-bar {
  width: 60%;
  max-width: 26px;
  min-height: 2px;
  background: linear-gradient(180deg, #4aa3dd, #2a8fd0);
  border-radius: 3px 3px 0 0;
  transition: opacity 0.15s;
}

.trend-bar.zero {
  background: #eef4fa;
  border-radius: 0;
}

.trend-col:hover .trend-bar {
  opacity: 0.75;
}

.trend-label {
  font-size: 11px;
  color: #7c94a8;
  white-space: nowrap;
}

.more {
  font-size: 12.5px;
  color: var(--his-primary);
  text-decoration: none;
}

.more:hover {
  text-decoration: underline;
}

.empty {
  padding: 24px;
  text-align: center;
  color: var(--his-muted);
  font-size: 13px;
}

@media (max-width: 1100px) {
  .kpi-grid,
  .fund-grid {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>