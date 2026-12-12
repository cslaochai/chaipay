import * as echarts from 'echarts'
import { WORLD_NODES, WORLD_NAME_CN, CROSS_SETTLE, DOMESTIC_CLEARING, DOMESTIC_CITY_COORD } from '@/lib/geo'
import { COUNTRY_CN } from '@/lib/countryCN'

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

/**
 * 逐笔流水展开成线。后端挂了逐笔（flows）就按笔展开，
 * 没挂就退回按国家/城市聚合的链路，每根线都带一个稳定的 key。
 */
function toLines(flows, respLinks, resolveFrom, mapper, tableName) {
  const lines = []
  ;(flows || []).forEach(f => {
    const from = resolveFrom(f.from)
    if (!from) {
      warnMissing(f.from, tableName)
      return
    }
    const line = mapper(f, from)
    line.key = f.no ? `F|${f.no}` : `F|${from.name}|${f.at || ''}|${f.amountMinor}`
    lines.push(line)
  })
  if (lines.length) return lines
  ;(respLinks || []).forEach(l => {
    const from = resolveFrom(l.fromCountry ?? l.fromCity)
    if (!from) {
      warnMissing(l.fromCountry ?? l.fromCity, tableName)
      return
    }
    lines.push({
      ...mapper({ no: l.fromCountry ?? l.fromCity, amountMinor: l.amountMinor }, from),
      count: l.count,
      key: `AGG|${from.name}`
    })
  })
  return lines
}

/**
 * 认不出的来源只提示一次。图上少一根线肉眼看不出来，台湾就这样静默消失了很久，
 * 所以这里留一条开发期告警，缺哪个节点补哪个。
 */
const warnedCodes = new Set()

function warnMissing(code, tableName) {
  if (!code || warnedCodes.has(code)) return
  warnedCodes.add(code)
  console.warn(`[flowMap] 来源「${code}」在 ${tableName} 里没有坐标，这笔飞线被跳过；请补 geo.js`)
}

/** 全球跨境链路：境外买家国家 / 地区 → 上海 CIPS */
export function buildGlobalLinks(resp) {
  const resolve = code => (WORLD_NODES[code] ? { name: WORLD_NODES[code].name, coord: WORLD_NODES[code].coord } : null)
  const lines = toLines(resp.flows, resp.links, resolve,
    (f, from) => ({
      fromName: from.name,
      toName: CROSS_SETTLE.name,
      coords: [from.coord, CROSS_SETTLE.coord],
      amountMinor: f.amountMinor,
      currency: f.currency,
      at: f.at
    }),
    'WORLD_NODES')
  return { lines, nodes: [] }
}

/** 国内本币流转：收单城市（含 HIS 院内扫码）→ 北京央行清算总中心 */
export function buildDomesticLinks(resp) {
  const resolve = city => (DOMESTIC_CITY_COORD[city] ? { name: city, coord: DOMESTIC_CITY_COORD[city] } : null)
  const lines = toLines(resp.flows, resp.links, resolve,
    (f, from) => ({
      fromName: from.name,
      toName: DOMESTIC_CLEARING.name,
      coords: [from.coord, DOMESTIC_CLEARING.coord],
      amountMinor: f.amountMinor,
      currency: f.currency || 'CNY',
      at: f.at
    }),
    'DOMESTIC_CITY_COORD')
  return { lines, nodes: [] }
}

/** 一笔流水的稳定标识：轮询时比对它就知道是不是新单 */
export function lineKey(l) {
  return l.key || `${l.fromName}|${l.amountMinor}|${l.at || ''}`
}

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
 * 只渲染底图。流水线、光点、节点都在面板自己那层 canvas 上画，
 * 所以这个 option 只在挂载时 setOption 一次，数据怎么变都不会让地图重绘。
 */
export function mapBaseOption({ mapName, zoom, center }) {
  return {
    backgroundColor: '#ffffff',
    animation: false,
    tooltip: tip(p => {
      if (p.componentType === 'geo') {
        const cn = mapName === 'world' ? (COUNTRY_CN[p.name] || WORLD_NAME_CN[p.name]) : p.name
        return cn ? `<div style="font-weight:600;color:#0e528f">${cn}</div>` : ''
      }
      return ''
    }),
    geo: {
      map: mapName,
      roam: true,
      zoom,
      ...(Array.isArray(center) ? { center } : {}),
      // 底图国名直接映射成中文，悬停和标签都不再冒英文
      ...(mapName === 'world' ? { nameMap: COUNTRY_CN } : {}),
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
    // 空序列让 geo 区域悬停的提示能正常触发，本身不画东西
    series: [{ name: '底图', type: 'scatter', coordinateSystem: 'geo', data: [] }],
    graphic: []
  }
}