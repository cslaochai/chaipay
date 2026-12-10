<script setup>
import { computed } from 'vue'
import mapflowApi from '@/api/mapflow'
import { buildDomesticLinks } from '@/lib/flowMap'
import { DOMESTIC_CLEARING } from '@/lib/geo'
import { amount, currencyText, time } from '@/lib/format'
import FlowMapPanel from './FlowMapPanel.vue'

const latest = (s) => (s?.flows || [])[0]
const hospitalCount = (s) => (s?.flows || []).filter(f => f.source === 'HIS').length
const merchantCount = (s) => (s?.flows || []).filter(f => f.source === 'MERCHANT').length
</script>

<template>
  <FlowMapPanel
    title="国内支付流转"
    subtitle="国内本币收单 / 院内扫码 → 北京·央行清算总中心"
    map-name="china"
    :zoom="1.62"
    :center="[104.2, 35.2]"
    line-color="#0e9488"
    :settle="DOMESTIC_CLEARING"
    tooltip-kind="domestic"
    :loader="mapflowApi.domestic"
    :builder="buildDomesticLinks"
  >
    <template #summary="{ summary }">
      <div class="kpis">
        <div class="kpi">
          <div class="kpi-label">今日国内笔数</div>
          <div class="kpi-value">{{ summary?.totalCount || 0 }}<span class="kpi-unit">笔</span></div>
        </div>
        <div class="kpi">
          <div class="kpi-label">流转金额</div>
          <div class="kpi-text">{{ amount(summary?.totalAmountMinor, 'CNY') }}<span class="kpi-unit">元</span></div>
        </div>
        <div class="kpi">
          <div class="kpi-label">来源构成（最近 120 笔）</div>
          <div class="kpi-text">
            院内扫码 {{ hospitalCount(summary) }} <span class="sep">/</span> 商户收单 {{ merchantCount(summary) }}
          </div>
        </div>
        <div class="kpi">
          <div class="kpi-label">最新一笔</div>
          <div class="kpi-text">
            <template v-if="latest(summary)">
              {{ amount(latest(summary).amountMinor, 'CNY') }}<span class="kpi-unit">元</span>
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
  border: 1px solid #e8f4f2;
  border-radius: 10px;
  padding: 12px 16px;
  background: linear-gradient(180deg, #fbfefd, #ffffff);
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
  color: #0b7c72;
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

.sep {
  color: #c3d6e8;
  margin: 0 4px;
}
</style>