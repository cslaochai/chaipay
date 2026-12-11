<script setup>
import mapflowApi from '@/api/mapflow'
import { buildDomesticLinks } from '@/lib/flowMap'
import { DOMESTIC_CLEARING } from '@/lib/geo'
import { amount, time } from '@/lib/format'
import FlowMapPanel from './FlowMapPanel.vue'

const latest = (s) => (s?.flows || [])[0]
/** 出发城市数：后端按城市聚合回来的链路条数，等于国内图上有几个省市的钱在往北京走 */
const cityCount = (s) => (s?.links || []).length
</script>

<template>
  <FlowMapPanel
    title="国内支付流转"
    subtitle="商户收单（含 HIS 院内扫码）→ 北京·央行清算总中心"
    map-name="china"
    :zoom="1.62"
    :center="[104.2, 35.2]"
    line-color="#0e9488"
    :settle="DOMESTIC_CLEARING"
    tooltip-kind="domestic"
    :loader="mapflowApi.domestic"
    :builder="buildDomesticLinks"
  >
    <template #summary="{ summary, flowCount }">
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
          <div class="kpi-label">在飞链路</div>
          <div class="kpi-value">{{ flowCount || 0 }}<span class="kpi-unit">条</span></div>
          <div class="kpi-foot">{{ cityCount(summary) }} 个出发城市 → 北京</div>
        </div>
        <div class="kpi">
          <div class="kpi-label">最新一笔</div>
          <div class="kpi-text">
            <template v-if="latest(summary)">
              {{ amount(latest(summary).amountMinor, 'CNY') }}<span class="kpi-unit">元</span>
              <span class="kpi-sub">{{ latest(summary).from }} {{ time(latest(summary).at).slice(11) }}</span>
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

.kpi-foot {
  margin-top: 6px;
  font-size: 12px;
  color: var(--muted);
}
</style>