<script setup>
import mapflowApi from '@/api/mapflow'
import { buildGlobalLinks } from '@/lib/flowMap'
import { CROSS_SETTLE } from '@/lib/geo'
import { amount, currencyText, time } from '@/lib/format'
import FlowMapPanel from './FlowMapPanel.vue'

const latest = (s) => (s?.flows || [])[0]
</script>

<template>
  <FlowMapPanel
    title="全球跨境结算流向"
    subtitle="境外买家 / 商户 → 上海 CIPS 跨境清算"
    map-name="world"
    :zoom="1.3"
    line-color="#1269b5"
    :settle="CROSS_SETTLE"
    tooltip-kind="global"
    :loader="mapflowApi.global"
    :builder="buildGlobalLinks"
  >
    <template #summary="{ summary }">
      <div class="kpis">
        <div class="kpi">
          <div class="kpi-label">今日跨境笔数</div>
          <div class="kpi-value">{{ summary?.totalCount || 0 }}<span class="kpi-unit">笔</span></div>
        </div>
        <div class="kpi">
          <div class="kpi-label">覆盖国家 / 地区</div>
          <div class="kpi-value">{{ summary?.links?.length || 0 }}<span class="kpi-unit">个</span></div>
        </div>
        <div class="kpi">
          <div class="kpi-label">结算币种</div>
          <div class="kpi-text">{{ summary?.currencies?.length ? summary.currencies.join(' / ') : '-' }}</div>
        </div>
        <div class="kpi">
          <div class="kpi-label">最新一笔</div>
          <div class="kpi-text">
            <template v-if="latest(summary)">
              {{ amount(latest(summary).amountMinor, latest(summary).currency) }}
              <span class="kpi-unit">{{ currencyText(latest(summary).currency) }}</span>
              <span class="kpi-sub">{{ time(latest(summary).at).slice(11) }}</span>
            </template>
            <template v-else>-</template>
          </div>
        </div>
      </div>
    </template>
  </FlowMapPanel>
</template>

<style scoped>
.kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.kpi {
  border: 1px solid #eaf1f8;
  border-radius: 10px;
  padding: 12px 16px;
  background: linear-gradient(180deg, #fbfdff, #ffffff);
}

.kpi-label {
  color: var(--muted);
  font-size: 12px;
}

.kpi-value {
  font-size: 26px;
  font-weight: 700;
  margin-top: 4px;
  font-family: 'SF Mono', Consolas, monospace;
  color: #0e528f;
}

.kpi-unit {
  font-size: 12px;
  font-weight: 500;
  color: var(--muted);
  margin-left: 3px;
}

.kpi-text {
  margin-top: 8px;
  font-size: 15px;
  font-weight: 600;
  color: #1b2a3a;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.kpi-sub {
  font-size: 12px;
  font-weight: 400;
  color: var(--muted);
  margin-left: 6px;
}
</style>