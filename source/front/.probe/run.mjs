import * as echarts from 'echarts'
import fs from 'node:fs'
import { flowOption } from './flowMap.mjs'

const world = JSON.parse(fs.readFileSync(new URL('./world.json', import.meta.url), 'utf8'))
echarts.registerMap('world', world)
const chart = echarts.init(null, null, { renderer: 'svg', ssr: true, width: 900, height: 640 })
const lines = [
  { fromName: 'United States', toName: '境内清算中心·上海', coords: [[-98.5, 39.8], [121.47, 31.23]], amountMinor: 4999, currency: 'USD', source: 'MERCHANT', at: '2026-12-10T11:25:46' },
  { fromName: 'Germany', toName: '境内清算中心·上海', coords: [[10.4, 51.1], [121.47, 31.23]], amountMinor: 8800, currency: 'EUR', source: 'MERCHANT', at: '2026-12-10T11:26:00' }
]
const nodes = [{ name: 'United States', value: [-98.5, 39.8] }, { name: 'Germany', value: [10.4, 51.1] }]
const opt = flowOption({ mapName: 'world', zoom: 1.3, center: undefined, links: lines, nodes, lineColor: '#1269b5', tooltipKind: 'global' })
chart.setOption(opt)
console.log('render ok, svg length =', chart.renderToSVGString().length)
