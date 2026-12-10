import * as echarts from 'echarts'
import fs from 'node:fs'
import { flowOption, buildGlobalLinks } from './flowMap.mjs'

const world = JSON.parse(fs.readFileSync(new URL('./world.json', import.meta.url), 'utf8'))
echarts.registerMap('world', world)
const chart = echarts.init(null, null, { renderer: 'svg', ssr: true, width: 900, height: 640 })
const resp = JSON.parse(fs.readFileSync(new URL('./global.json', import.meta.url), 'utf8')).data
console.log('flows field:', resp.flows, 'links:', resp.links?.length)
const built = buildGlobalLinks(resp)
console.log('built lines:', built.lines.length, 'nodes:', built.nodes.length)
const opt = flowOption({ mapName: 'world', zoom: 1.3, center: undefined, links: built.lines, nodes: built.nodes, lineColor: '#1269b5', tooltipKind: 'global' })
console.log('option series:', opt.series.map(s => s.type + ':' + (s.data ? s.data.length : '?')))
chart.setOption(opt)
console.log('render ok', chart.renderToSVGString().length)
process.exit(0)
