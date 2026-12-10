import * as echarts from 'echarts'
import { WORLD_NODES, SETTLE_CENTER, DOMESTIC_CITY_COORD } from '@/lib/geo'
import { money, time } from '@/lib/format'

let geoRegistered = false

/** 注册中国省界 + 世界国界两份地图边界，全局只加载一次 */
export async function registerFlowMaps() {
  if (geoRegistered) return
  const [chinaRes, worldRes] = await Promise.all([
    fetch('/geo/china.json').then(r => r.json()),
    fetch('/geo/world.json').then(r => r.json())
  ])
  echarts.registerMap('china', chinaRes)
  echarts.registerMap('world', worldRes)
  geoRegistered = true
}

/** 节点只从真实链路提取：起点有连线才打点；终点统一是清算中心，由单独一层脉冲画 */
function collectNodes(links) {
  const map = new Map()
  links.forEach(l => {
    if (l.fromName !== SETTLE_CENTER.name) map.set(l.fromName, l.coords[0])
  })
  return [...map.entries()].map(([name, coord]) => ({ name, value: [...coord] }))
}

/**
 * 逐笔流水画线：一笔交易一根线，才有「钱在一笔一笔往外走」的感觉。
 * 后端挂了逐笔（flows）就按笔展开，没挂则退回按国家/城市聚合的链路。
 */
function toLines(flows, respLinks, resolveFrom, mapper) {
  const lines = []
  ;(flows || []).forEach(f => {
    const from = resolveFrom(f.from)
    if (!from) return
    lines.push(mapper(f, from))
  })
  if (lines.length) return lines
  ;(respLinks || []).forEach(l => {
    const from = resolveFrom(l.fromCountry ?? l.fromCity)
    if (!from) return
    lines.push({
      ...mapper({ no: l.fromCountry ?? l.fromCity, amountMinor: l.amountMinor, source: 'AGG' }, from),
      count: l.count
    })
  })
  return lines
}

/** 全球跨境链路：境外买家国家 → 境内清算中心 */
export function buildGlobalLinks(resp) {
  const lines = toLines(resp.flows, resp.links,
    code => (WORLD_NODES[code] ? { name: WORLD_NODES[code].name, coord: WORLD_NODES[code].coord } : null),
    (f, from) => ({
      fromName: from.name,
      toName: SETTLE_CENTER.name,
      coords: [from.coord, SETTLE_CENTER.coord],
      amountMinor: f.amountMinor,
      currency: f.currency,
      at: f.at,
      source: f.source
    }))
  return { lines, nodes: collectNodes(lines) }
}

/** 国内本币流转：买家城市（含 HIS 院内扫码）→ 境内清算中心 */
export function buildDomesticLinks(resp) {
  const lines = toLines(resp.flows, resp.links,
    city => (DOMESTIC_CITY_COORD[city] ? { name: city, coord: DOMESTIC_CITY_COORD[city] } : null),
    (f, from) => ({
      fromName: from.name,
      toName: SETTLE_CENTER.name,
      coords: [from.coord, SETTLE_CENTER.coord],
      amountMinor: f.amountMinor,
      currency: f.currency || 'CNY',
      at: f.at,
      source: f.source
    }))
  return { lines, nodes: collectNodes(lines) }
}

/** 分三条曲率带：同一国家连着好几笔时不会叠成一条，画出来是散开的扇面 */
function splitBands(lines) {
  const bands = [[], [], []]
  lines.forEach((l, i) => bands[i % 3].push(l))
  return bands
}

const BAND_CURVENESS = [0.16, -0.2, 0.3]
const BAND_PERIOD = [3.6, 4.2, 4.8]

function tip(formatter) {
  return {
    trigger: 'item',
    backgroundColor: 'rgba(255,255,255,0.97)',
    borderColor: '#dbe6f2',
    borderWidth: 1,
    padding: [8, 12],
    textStyle: { color: '#1b2a3a', fontSize: 12 },
    extraCssText: 'box-shadow:0 6px 20px rgba(11,79,138,.12);border-radius:8px;',
    formatter
  }
}

/**
 * 流向地图 option：逐笔飞线（三条曲率带各带一组光点）+ 节点涟漪 + 清算中心脉冲。
 * 空链路时只留底图与一行说明，不画任何装饰线——没有真实交易就没有方向。
 */
export function flowOption({ mapName, zoom, center, lines, nodes, lineColor, tooltipKind }) {
  const bands = splitBands(lines || [])

  // 三条曲率带的 series 恒定存在（没数据就是空数组）：每 5 秒轮询只换 data，
  // series 数量不变，飞线动画就不会一刷新就从头再来一遍
  const series = bands.map((data, idx) => ({
    name: `资金流-${idx + 1}`,
    type: 'lines',
    coordinateSystem: 'geo',
    zlevel: 3,
    effect: {
      show: true,
      period: BAND_PERIOD[idx],
      trailLength: 0.6,
      symbol: 'circle',
      symbolSize: 5,
      color: lineColor,
      trailOpacity: 0.85
    },
    lineStyle: {
      color: lineColor,
      width: 1.1,
      opacity: 0.34,
      curveness: BAND_CURVENESS[idx]
    },
    emphasis: { lineStyle: { width: 2.2, opacity: 0.85 } },
    data
  }))

  // 节点散点：有连线才打点；清算中心单独给一层脉冲，屏幕上认得出钱往哪汇
  series.push({
    name: '参与方',
    type: 'effectScatter',
    coordinateSystem: 'geo',
    zlevel: 4,
    symbolSize: 8,
    rippleEffect: { brushType: 'stroke', scale: 2.6, period: 4 },
    label: {
      show: true,
      formatter: '{b}',
      position: 'right',
      fontSize: 11,
      color: '#33526b',
      textBorderColor: '#fff',
      textBorderWidth: 2
    },
    itemStyle: { color: lineColor, shadowBlur: 8, shadowColor: 'rgba(18,105,181,0.35)' },
    labelLayout: { hideOverlap: true },
    data: nodes || []
  })

  series.push({
    name: '清算中心',
    type: 'effectScatter',
    coordinateSystem: 'geo',
    zlevel: 5,
    symbolSize: 12,
    rippleEffect: { brushType: 'fill', scale: 4, period: 3 },
    label: {
      show: true,
      formatter: SETTLE_CENTER.name,
      position: 'bottom',
      distance: 6,
      fontSize: 11,
      fontWeight: 600,
      color: '#0e528f',
      textBorderColor: '#fff',
      textBorderWidth: 2
    },
    itemStyle: { color: '#0e528f', shadowBlur: 12, shadowColor: 'rgba(14,82,143,0.45)' },
    data: (lines || []).length ? [{ name: SETTLE_CENTER.name, value: SETTLE_CENTER.coord }] : []
  })

  return {
    backgroundColor: '#ffffff',
    tooltip: tip(p => {
      if (p.seriesType === 'lines') {
        const d = p.data
        const label = d.source === 'HIS' ? '院内扫码' : d.source === 'AGG' ? '合计' : '商户收单'
        return [
          `<div style="font-weight:600;color:#0e528f">${d.fromName} → ${d.toName}</div>`,
          `<div style="margin-top:4px">${label}　${money(d.amountMinor, d.currency)}</div>`,
          d.count ? `<div style="color:#64808f">${d.count} 笔</div>` : '',
          d.at && tooltipKind ? `<div style="color:#64808f">${time(d.at)}</div>` : ''
        ].join('')
      }
      return `<div style="font-weight:600">${p.name}</div>`
    }),
    geo: {
      map: mapName,
      roam: true,
      zoom,
      ...(Array.isArray(center) ? { center } : {}),
      scaleLimit: { min: 0.8, max: 8 },
      label: { show: false },
      itemStyle: {
        // 白底上省界要看得清：陆地给极浅冷灰，边界线加深一档
        areaColor: mapName === 'world' ? '#ffffff' : '#f5f9fd',
        borderColor: mapName === 'world' ? '#cfdfee' : '#9fbcd8',
        borderWidth: 1,
        shadowColor: 'rgba(18,105,181,0.10)',
        shadowBlur: 14,
        shadowOffsetY: 6
      },
      emphasis: {
        label: { show: false },
        itemStyle: { areaColor: '#e8f2fb', borderColor: '#7fa8cd' }
      }
    },
    graphic: [],
    series
  }
}