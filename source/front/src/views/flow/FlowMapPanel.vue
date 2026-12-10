<script setup>
import { ref, onMounted, onUnmounted, nextTick } from 'vue'
import * as echarts from 'echarts'
import { registerFlowMaps, flowOption } from '@/lib/flowMap'

const props = defineProps({
  title: String,
  subtitle: String,
  mapName: { type: String, required: true },
  zoom: { type: Number, default: 1.2 },
  center: { type: Array, default: undefined },
  lineColor: { type: String, default: '#1269b5' },
  tooltipKind: { type: String, default: 'global' },
  loader: { type: Function, required: true },
  builder: { type: Function, required: true }
})

const chartRef = ref(null)
let chart = null
const loading = ref(false)
const autoRefresh = ref(true)
const summary = ref(null)
const flowCount = ref(0)
const updatedAt = ref('')
const failed = ref('')
let timer = null

async function load() {
  loading.value = true
  try {
    const resp = await props.loader()
    summary.value = resp
    const { lines, nodes } = props.builder(resp)
    flowCount.value = lines.length
    updatedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
    failed.value = ''
    // 不 notMerge：series 结构固定，只换 data，飞线动画能一直走，不会每 5 秒重头再来
    chart?.setOption(flowOption({
      mapName: props.mapName,
      zoom: props.zoom,
      center: props.center,
      lines,
      nodes,
      lineColor: props.lineColor,
      tooltipKind: props.tooltipKind
    }))
  } catch (e) {
    failed.value = e?.message || '接口异常'
  } finally {
    loading.value = false
  }
}

function schedule() {
  if (timer) clearInterval(timer)
  if (autoRefresh.value) timer = setInterval(load, 5000)
}

function onResize() {
  chart?.resize()
}

defineExpose({ refresh: load })

onMounted(async () => {
  await registerFlowMaps()
  await nextTick()
  chart = echarts.init(chartRef.value)
  await load()
  schedule()
  window.addEventListener('resize', onResize)
})

onUnmounted(() => {
  if (timer) clearInterval(timer)
  window.removeEventListener('resize', onResize)
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div class="title-wrap">
        <h2>{{ title }}</h2>
        <span class="live" :class="{ on: autoRefresh }">
          <i class="dot"></i>{{ autoRefresh ? '实时' : '已暂停' }}
        </span>
        <span class="stamp">更新 {{ updatedAt || '--:--:--' }}</span>
      </div>
      <div class="toolbar">
        <el-switch v-model="autoRefresh" active-text="5s 自动刷新" @change="schedule" />
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>
    </div>

    <slot name="summary" :summary="summary" :flow-count="flowCount" />

    <div class="panel map-panel">
      <div class="panel-title">
        <h3>{{ subtitle }}</h3>
        <span class="hint">每笔成功交易一根飞线，只画真实发生过的流转</span>
      </div>

      <div class="map-wrap">
        <div ref="chartRef" class="map-canvas"></div>
      </div>

      <div v-if="failed" class="err">数据接口异常：{{ failed }}</div>
    </div>
  </div>
</template>

<style scoped>
/* 这两页是观察大屏：白底、整屏高，不跟列表页共用浅蓝底 */
.page {
  margin: -12px;
  padding: 14px 16px 16px;
  background: #fff;
  min-height: calc(100vh - 64px);
}

.title-wrap {
  display: flex;
  align-items: center;
  gap: 12px;
}

.live {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 22px;
  padding: 0 9px;
  border-radius: 11px;
  background: #f2f5f8;
  color: #8aa4b8;
  font-size: 12px;
}

.live .dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #b8c8d6;
}

.live.on {
  background: #eaf7ef;
  color: #12915f;
}

.live.on .dot {
  background: #17b26a;
  box-shadow: 0 0 0 0 rgba(23, 178, 106, 0.6);
  animation: live-pulse 1.6s infinite;
}

@keyframes live-pulse {
  0% { box-shadow: 0 0 0 0 rgba(23, 178, 106, 0.55); }
  70% { box-shadow: 0 0 0 7px rgba(23, 178, 106, 0); }
  100% { box-shadow: 0 0 0 0 rgba(23, 178, 106, 0); }
}

.stamp {
  color: #9bb0c2;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.map-panel {
  margin-top: 12px;
  padding: 12px 14px 8px;
  border-color: #e8f0f8;
  box-shadow: none;
}

.map-panel:hover {
  box-shadow: none;
}

.map-wrap {
  position: relative;
}

.map-canvas {
  width: 100%;
  height: clamp(640px, calc(100vh - 292px), 1400px);
  background: #fff;
}

.empty {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  pointer-events: none;
  color: #7d94a8;
  font-size: 14px;
}

.empty p {
  margin: 0;
}

.empty .sub {
  color: #a6b8c8;
  font-size: 12px;
}

.err {
  padding: 6px 2px 2px;
  color: #d92d20;
  font-size: 12px;
}
</style>