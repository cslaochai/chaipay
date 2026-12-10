<script setup>
import { ref, onMounted, onUnmounted, nextTick } from 'vue'
import * as echarts from 'echarts'
import { registerFlowMaps, mapBaseOption, lineKey } from '@/lib/flowMap'
import { CROSS_SETTLE } from '@/lib/geo'

/** 轮询节奏：高频造数时一秒一问，新单才能按真实时刻错开进场 */
const POLL_MS = 1000
/** 一笔成交从起点到清算中心飞多久，飞完这条线再淡出 */
const FLY_MS = 3800
/** 到站后中心点扩散一圈涟漪的时间 */
const RIPPLE_MS = 700
/** 同屏最多几条飞线：再多人眼也分不清，还会拖慢逐帧绘制 */
const MAX_ACTIVE = 48
/** 后端时刻最多能追认多久的延迟，超出的按刚出发处理 */
const MAX_LAG = FLY_MS * 0.92

const props = defineProps({
  title: String,
  subtitle: String,
  mapName: { type: String, required: true },
  zoom: { type: Number, default: 1.2 },
  center: { type: Array, default: undefined },
  lineColor: { type: String, default: '#1269b5' },
  /** 汇聚终点：跨境图是上海 CIPS，国内图是北京清算总中心 */
  settle: { type: Object, default: () => CROSS_SETTLE },
  tooltipKind: { type: String, default: 'global' },
  loader: { type: Function, required: true },
  builder: { type: Function, required: true }
})

const chartRef = ref(null)
const layerRef = ref(null)
const loading = ref(false)
const summary = ref(null)
const flowCount = ref(0)
const updatedAt = ref('')
const failed = ref('')

let chart = null
let ctx = null
let raf = 0
let timer = null

/**
 * 图上所有的线和点都画在自己的一层 canvas 上，跟 echarts 的底图彻底分开：
 * 底图只 setOption 一次，后面的数据变化只改这层画布，
 * 所以加一笔新单不会让整张图（包括已有的线）重新来一遍。
 */
const flows = []
const known = new Set()
const aggCount = new Map()
let primed = false
let lastSig = ''

/** 同一个 key 固定同一条弧度，线不会因为刷新而跳位置 */
function curveOf(key) {
  let h = 0
  for (let i = 0; i < key.length; i++) h = (h * 31 + key.charCodeAt(i)) % 9973
  const sign = h % 2 ? 1 : -1
  return sign * (0.14 + (h % 13) / 60)
}

function hexA(hex, a) {
  const s = String(hex).replace('#', '')
  const n = parseInt(s.length === 3 ? s.split('').map(x => x + x).join('') : s, 16)
  return `rgba(${(n >> 16) & 255},${(n >> 8) & 255},${n & 255},${a})`
}

/** 后端 LocalDateTime 形如「2026-12-10 14:03:05」，换成毫秒；解析不了返回 NaN */
function atMs(s) {
  if (!s) return NaN
  return Date.parse(String(s).replace(' ', 'T'))
}

function project(coord) {
  if (!chart || !coord) return null
  const p = chart.convertToPixel({ geoIndex: 0 }, coord)
  return Array.isArray(p) && isFinite(p[0]) && isFinite(p[1]) ? p : null
}

function control(p0, p1, curve) {
  const dx = p1[0] - p0[0]
  const dy = p1[1] - p0[1]
  const len = Math.hypot(dx, dy) || 1
  return [(p0[0] + p1[0]) / 2 - (dy / len) * curve * len, (p0[1] + p1[1]) / 2 + (dx / len) * curve * len]
}

function quad(p0, c, p1, t) {
  const u = 1 - t
  return [
    u * u * p0[0] + 2 * u * t * c[0] + t * t * p1[0],
    u * u * p0[1] + 2 * u * t * c[1] + t * t * p1[1]
  ]
}

/** 沿飞行弧线从起点描到 t 处，得到光点已经走过的那一段轨迹 */
function tracePath(p0, c, p1, t) {
  const path = new Path2D()
  const steps = Math.max(2, Math.ceil(t * 56))
  path.moveTo(p0[0], p0[1])
  for (let i = 1; i <= steps; i++) {
    const q = quad(p0, c, p1, (t * i) / steps)
    path.lineTo(q[0], q[1])
  }
  return path
}

function resizeLayer() {
  const el = layerRef.value
  if (!el || !chart) return
  const w = chart.getWidth()
  const h = chart.getHeight()
  const dpr = window.devicePixelRatio || 1
  el.width = Math.round(w * dpr)
  el.height = Math.round(h * dpr)
  el.style.width = `${w}px`
  el.style.height = `${h}px`
  ctx = el.getContext('2d')
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
}

function frame(ts) {
  raf = requestAnimationFrame(frame)
  if (!ctx || !chart) return
  const now = ts
  const w = chart.getWidth()
  const h = chart.getHeight()
  ctx.clearRect(0, 0, w, h)

  const center = project(props.settle.coord)
  if (!center) return

  for (let i = flows.length - 1; i >= 0; i--) {
    if (now - flows[i].addedAt > FLY_MS + RIPPLE_MS) flows.splice(i, 1)
  }
  flowCount.value = flows.length

  const color = props.lineColor

  // 先把起点和控制点算好，两遍绘制共用
  const items = []
  flows.forEach(f => {
    const p0 = project(f.from)
    if (!p0) return
    items.push({ f, p0, c: control(p0, center, f.curve), age: now - f.addedAt })
  })

  // 第一遍只画轨迹：起点连到光点当前位置，尾部虚、头部实，
  // 光点飞到哪这段线就长到哪，落地后整条线跟着涟漪一起淡掉
  ctx.lineCap = 'round'
  ctx.lineJoin = 'round'
  items.forEach(({ p0, c, age }) => {
    const landed = age > FLY_MS
    const t = landed ? 1 : age / FLY_MS
    const lineFade = landed ? 1 - (age - FLY_MS) / RIPPLE_MS : 1
    if (t <= 0 || lineFade <= 0) return
    const head = quad(p0, c, center, t)
    const path = tracePath(p0, c, center, t)
    // 刚起飞那几帧两点几乎重合，渐变会退化，先按纯色画
    const grad = Math.hypot(head[0] - p0[0], head[1] - p0[1]) < 6
      ? null
      : ctx.createLinearGradient(p0[0], p0[1], head[0], head[1])
    if (grad) {
      grad.addColorStop(0, hexA(color, 0.05 * lineFade))
      grad.addColorStop(0.6, hexA(color, 0.3 * lineFade))
      grad.addColorStop(1, hexA(color, 0.92 * lineFade))
    }
    ctx.strokeStyle = hexA(color, 0.09 * lineFade)
    ctx.lineWidth = 5
    ctx.stroke(path)
    ctx.strokeStyle = grad || hexA(color, 0.5 * lineFade)
    ctx.lineWidth = 1.7
    ctx.stroke(path)
  })

  // 第二遍画起点、国家名、光点和落地涟漪，压在线上面
  ctx.font = '11px "PingFang SC", "Microsoft YaHei", sans-serif'
  ctx.textAlign = 'left'
  ctx.textBaseline = 'middle'
  const placed = []
  const named = new Set()
  const fits = (x, y, bw, bh) => !placed.some(r => x < r.x + r.w && x + bw > r.x && y < r.y + r.h && y + bh > r.y)

  items.forEach(({ f, p0, c, age }) => {
    if (age > FLY_MS) {
      // 落地：中心点扩一圈，扩完就结束
      const p = Math.min(1, (age - FLY_MS) / RIPPLE_MS)
      ctx.beginPath()
      ctx.arc(center[0], center[1], 7 + 22 * p, 0, Math.PI * 2)
      ctx.strokeStyle = hexA(color, 0.4 * (1 - p))
      ctx.lineWidth = 1.6
      ctx.stroke()
      return
    }

    const t = age / FLY_MS
    const fade = 1 - t * 0.8

    // 起点：一个点 + 国家名，随光点出发逐渐淡掉
    ctx.beginPath()
    ctx.arc(p0[0], p0[1], 2.6, 0, Math.PI * 2)
    ctx.fillStyle = hexA(color, 0.3 + 0.5 * fade)
    ctx.fill()
    ctx.lineWidth = 1.2
    ctx.strokeStyle = '#fff'
    ctx.stroke()

    const tw = ctx.measureText(f.name).width
    const th = 13
    // 同一个来源同时飞来好几笔时只标一次名，否则地名会叠成一坨
    if (!named.has(f.name)) {
      named.add(f.name)
      const cands = [
        [p0[0] + 7, p0[1]],
        [p0[0] + 7, p0[1] - 14],
        [p0[0] + 7, p0[1] + 14],
        [p0[0] - tw - 7, p0[1]],
        [p0[0] - tw - 7, p0[1] - 14]
      ]
      let pos = cands[cands.length - 1]
      for (const [cx, cy] of cands) {
        if (fits(cx - 1, cy - th / 2, tw + 2, th)) { pos = [cx, cy]; break }
      }
      placed.push({ x: pos[0] - 1, y: pos[1] - th / 2, w: tw + 2, h: th })
      ctx.globalAlpha = fade
      ctx.lineWidth = 3
      ctx.strokeStyle = '#fff'
      ctx.strokeText(f.name, pos[0], pos[1])
      ctx.fillStyle = '#33526b'
      ctx.fillText(f.name, pos[0], pos[1])
      ctx.globalAlpha = 1
    }

    // 光点：一团柔光带个亮点，压在轨迹头部
    const head = quad(p0, c, center, t)
    const g = ctx.createRadialGradient(head[0], head[1], 0, head[0], head[1], 13)
    g.addColorStop(0, hexA(color, 0.5))
    g.addColorStop(1, hexA(color, 0))
    ctx.beginPath()
    ctx.arc(head[0], head[1], 13, 0, Math.PI * 2)
    ctx.fillStyle = g
    ctx.fill()
    ctx.beginPath()
    ctx.arc(head[0], head[1], 3, 0, Math.PI * 2)
    ctx.fillStyle = color
    ctx.fill()
    ctx.beginPath()
    ctx.arc(head[0], head[1], 1.1, 0, Math.PI * 2)
    ctx.fillStyle = '#ffffff'
    ctx.fill()
  })

  // 清算中心：标签放到右下角，不压在汇聚点上
  ctx.beginPath()
  ctx.arc(center[0], center[1], 5, 0, Math.PI * 2)
  ctx.fillStyle = '#0e528f'
  ctx.fill()
  ctx.lineWidth = 2
  ctx.strokeStyle = '#fff'
  ctx.stroke()
  ctx.textAlign = 'left'
  ctx.font = '600 11px "PingFang SC", "Microsoft YaHei", sans-serif'
  ctx.lineWidth = 3
  ctx.strokeStyle = '#fff'
  ctx.strokeText(props.settle.name, center[0] + 10, center[1] + 16)
  ctx.fillStyle = '#0e528f'
  ctx.fillText(props.settle.name, center[0] + 10, center[1] + 16)
}

async function load() {
  loading.value = true
  try {
    const resp = await props.loader()
    // 总量没变就不动界面：KPI 和时间戳都不重刷，页面在没新单时是完全静止的
    const sig = `${resp?.totalCount}|${resp?.links?.length}|${resp?.currencies?.length}`
    if (sig !== lastSig) {
      lastSig = sig
      summary.value = resp
      updatedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
    }
    const { lines } = props.builder(resp)
    failed.value = ''

    if (!primed) {
      // 第一次进来只记账，不画线：历史流水一根都不补
      primed = true
      lines.forEach(l => {
        const k = lineKey(l)
        known.add(k)
        if (l.count != null) aggCount.set(k, l.count)
      })
      return
    }

    const now = performance.now()
    // 浏览器和后台同一台机器，用后端发生的时刻换算动画起点：
    // 一秒内可能来了四五笔，各自从自己那一刻起飞，不会一拍一撮同时冒出来
    const wall = Date.now()
    lines.forEach(l => {
      const k = lineKey(l)
      let isNew = false
      if (l.count != null) {
        // 后端只给聚合口径时，用笔数变化判断是不是刚来了新单
        const prev = aggCount.has(k) ? aggCount.get(k) : 0
        if (l.count > prev) {
          aggCount.set(k, l.count)
          isNew = true
        }
      } else if (!known.has(k)) {
        known.add(k)
        isNew = true
      }
      if (!isNew) return
      const early = wall - atMs(l.at)
      const lag = Number.isFinite(early) ? Math.min(Math.max(early, 0), MAX_LAG) : 0
      const idx = flows.findIndex(f => f.key === k)
      if (idx >= 0) flows.splice(idx, 1)
      flows.push({
        key: k,
        name: l.fromName,
        from: l.coords[0],
        amountMinor: l.amountMinor,
        currency: l.currency,
        count: l.count,
        addedAt: now - lag,
        curve: curveOf(k)
      })
    })
    // 高频时挂太多线只会糊成一团，超出的按先来先走
    while (flows.length > MAX_ACTIVE) flows.shift()
    // 只记最近这么多笔的键，跑一整天也不会把 set 撑大
    if (known.size > 1500) {
      known.clear()
      lines.forEach(l => known.add(lineKey(l)))
    }
    flowCount.value = flows.length
  } catch (e) {
    failed.value = e?.message || '接口异常'
  } finally {
    loading.value = false
  }
}

function onResize() {
  chart?.resize()
  resizeLayer()
}

defineExpose({ refresh: load })

onMounted(async () => {
  await registerFlowMaps()
  await nextTick()
  chart = echarts.init(chartRef.value)
  chart.setOption(mapBaseOption({ mapName: props.mapName, zoom: props.zoom, center: props.center }))
  resizeLayer()
  await load()
  timer = setInterval(load, POLL_MS)
  raf = requestAnimationFrame(frame)
  window.addEventListener('resize', onResize)
})

onUnmounted(() => {
  if (timer) clearInterval(timer)
  if (raf) cancelAnimationFrame(raf)
  window.removeEventListener('resize', onResize)
  chart?.dispose()
  chart = null
  ctx = null
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div class="title-wrap">
        <h2>{{ title }}</h2>
        <span class="live on"><i class="dot"></i>实时</span>
        <span class="stamp">更新 {{ updatedAt || '--:--:--' }}</span>
      </div>
      <div class="toolbar">
        <el-button @click="load">刷新</el-button>
      </div>
    </div>

    <slot name="summary" :summary="summary" :flow-count="flowCount" />

    <div class="panel map-panel">
      <div class="panel-title">
        <h3>{{ subtitle }}</h3>
        <span class="hint">页面打开后真实成交的支付，会从来源地拉出一条连线飞向{{ settle.name }}，到站后连线淡出</span>
      </div>

      <div class="map-wrap">
        <div ref="chartRef" class="map-canvas"></div>
        <canvas ref="layerRef" class="flow-layer"></canvas>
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
  /* 100% 跟着 .main 的内容高度走，别用 100vh：外加上下留白会多出 30px 竖向滚动条 */
  min-height: 100%;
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
  height: clamp(640px, calc(100vh - 306px), 1400px);
  background: #fff;
}

.flow-layer {
  position: absolute;
  left: 0;
  top: 0;
  pointer-events: none;
  z-index: 3;
}

.err {
  padding: 6px 2px 2px;
  color: #d92d20;
  font-size: 12px;
}
</style>