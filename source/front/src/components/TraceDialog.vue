<script setup>
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import traceApi from '@/api/trace'
import {
  amount, countryText, currencyText, paymentMethodText, statusText, time,
  traceExtraLabel, traceExtraValue, traceDetailText,
  traceStatusText, traceStatusType, durationText
} from '@/lib/format'

/**
 * 交易链路弹框：一笔单从受理到通知走过的每一段，就地看，不切页面。
 * 交易列表的「链路」、联调台提交后的「看链路」都走这一个组件。
 */
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  intentNo: { type: String, default: '' },
  width: { type: String, default: '980px' }
})

const emit = defineEmits(['update:modelValue'])

const open = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const loading = ref(false)
const data = ref(null)

const intent = computed(() => data.value?.intent || null)
const nodes = computed(() => data.value?.nodes || [])

/** 段落中文名与序号：时间轴左侧那条主干要能一眼看出走到第几段 */
const STAGES = [
  { key: 'CREATE', label: '受理' },
  { key: 'RISK', label: '风控' },
  { key: 'FX', label: '锁汇' },
  { key: 'FX_DEAL', label: '交割' },
  { key: 'CHANNEL', label: '通道' },
  { key: 'CAPTURE', label: '请款' },
  { key: 'DECLARATION', label: '申报' },
  { key: 'SETTLEMENT', label: '清算' },
  { key: 'PAYOUT', label: '出款' },
  { key: 'NOTIFY', label: '通知' }
]

const stageLabel = (stage) => STAGES.find(s => s.key === stage)?.label || stage
const doneCount = computed(() => STAGES.filter(s => nodes.value.some(n => n.stage === s.key)).length)

/** 全程耗时：最后一段落地时刻 - 受理时刻，直接用各段间隔累加，跨天也不会算错 */
const totalMs = computed(() => nodes.value.reduce((sum, n) => sum + (Number(n.elapsedMs) || 0), 0))

/** 状态落色：按段落取色，失败红、进行/待处理橙、其余绿 */
function tagType(node) {
  return traceStatusType(node.stage, node.status)
}

/** 左侧圆点与竖线的颜色跟着该段结果走，与标签保持一致 */
function stepClass(node) {
  const t = tagType(node)
  return t === 'danger' ? 'bad' : (t === 'warning' ? 'warn' : 'ok')
}

async function load() {
  const no = String(props.intentNo || '').trim()
  if (!no) return
  loading.value = true
  data.value = null
  try {
    data.value = await traceApi.detail(no)
  } catch {
    data.value = null
    ElMessage.warning('这笔单没有取到链路，检查单号是否正确')
  } finally {
    loading.value = false
  }
}

watch(
  () => [props.modelValue, props.intentNo],
  ([visible]) => {
    if (visible) load()
  }
)
</script>

<template>
  <el-dialog v-model="open" :title="`交易链路 · ${intentNo || '-'}`" :width="width" append-to-body destroy-on-close>
    <div v-loading="loading" class="trace-body">
      <template v-if="intent">
        <div class="summary">
          <div class="cell">
            <span>交易金额</span>
            <b>{{ amount(intent.amountMinor, intent.currency) }} <i>{{ intent.currency }}</i></b>
          </div>
          <div class="cell">
            <span>结算金额</span>
            <b v-if="intent.settleCurrency">
              {{ amount(intent.settleAmountMinor, intent.settleCurrency) }} <i>{{ intent.settleCurrency }}</i>
            </b>
            <b v-else>-</b>
          </div>
          <div class="cell">
            <span>锁定汇率</span>
            <b class="mono">{{ intent.fxRate || '-' }}</b>
          </div>
          <div class="cell">
            <span>交易发生地</span>
            <b>{{ countryText(intent.country) }}</b>
          </div>
          <div class="cell">
            <span>商户</span>
            <b>{{ intent.merchantName }}</b>
          </div>
          <div class="cell">
            <span>商户订单号</span>
            <b class="mono">{{ intent.orderNo }}</b>
          </div>
          <div class="cell">
            <span>支付方式</span>
            <b>{{ paymentMethodText(intent.paymentMethod || 'CARD') }} <i v-if="intent.cardBin">· {{ intent.cardBin }}</i></b>
          </div>
          <div class="cell">
            <span>受理时间</span>
            <b>{{ time(intent.createdAt) }}</b>
          </div>
        </div>

        <div class="head-line">
          <h3>链路时间轴</h3>
          <div class="head-right">
            <span class="muted">共 {{ nodes.length }} 个节点 · 已完成 {{ doneCount }}/{{ STAGES.length }} 段</span>
            <span v-if="totalMs" class="muted">全程 {{ durationText(totalMs) }}</span>
            <el-tag :type="tagType({ stage: 'CREATE', status: intent.status })" effect="light">{{ statusText(intent.status) }}</el-tag>
          </div>
        </div>

        <ol class="steps">
          <li v-for="(node, i) in nodes" :key="i" :class="['step', stepClass(node)]">
            <div class="dot"></div>
            <div class="body">
              <div class="row1">
                <span class="at">{{ node.at || '-' }}</span>
                <span v-if="i > 0" class="gap">+{{ durationText(node.elapsedMs) }}</span>
                <span class="stage">{{ stageLabel(node.stage) }}</span>
                <span class="title">{{ node.title }}</span>
                <el-tag :type="tagType(node)" effect="plain" size="small">{{ traceStatusText(node.stage, node.status) }}</el-tag>
              </div>
              <div class="detail">{{ traceDetailText(node.detail) }}</div>
              <div v-if="node.amountMinor !== null && node.amountMinor !== undefined" class="money">
                {{ amount(node.amountMinor, node.currency) }} <i>{{ currencyText(node.currency) }}</i>
              </div>
              <div v-if="node.extra && Object.keys(node.extra).length" class="extra">
                <span v-for="(v, k) in node.extra" :key="k" class="kv">{{ traceExtraLabel(k) }}<em>{{ traceExtraValue(k, v) }}</em></span>
              </div>
            </div>
          </li>
        </ol>

        <div v-if="!nodes.length" class="empty muted">这笔单没有任何节点，检查单号是否正确</div>
      </template>

      <div v-else-if="!loading" class="empty muted">没有取到链路数据</div>
    </div>

    <template #footer>
      <el-button size="small" :loading="loading" @click="load">刷新</el-button>
      <el-button size="small" type="primary" @click="open = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.trace-body {
  min-height: 160px;
  max-height: 62vh;
  overflow-y: auto;
  padding-right: 4px;
}

.summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 1px;
  background: var(--line);
  border: 1px solid var(--line);
  border-radius: 6px;
  overflow: hidden;
}

.cell {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 12px;
  background: #fff;
}

.cell span {
  font-size: 12px;
  color: var(--muted);
}

.cell b {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
}

.cell b i {
  font-style: normal;
  font-size: 12px;
  color: var(--muted);
  font-weight: 400;
}

.mono {
  font-family: 'SF Mono', Consolas, monospace;
}

.head-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 16px 0 4px;
}

.head-line h3 {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
}

.head-right {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}

/* 时间轴：左侧竖线串所有节点，颜色只表达该段结果 */
.steps {
  list-style: none;
  margin: 4px 0 0;
  padding: 0 0 0 4px;
}

.step {
  position: relative;
  display: flex;
  gap: 14px;
  padding: 0 0 18px 0;
}

.step::before {
  content: '';
  position: absolute;
  left: 5px;
  top: 16px;
  bottom: -2px;
  width: 2px;
  background: var(--line);
}

.step:last-child::before {
  display: none;
}

.dot {
  flex: 0 0 12px;
  width: 12px;
  height: 12px;
  margin-top: 4px;
  border-radius: 50%;
  background: var(--ok);
  box-shadow: 0 0 0 3px rgba(18, 145, 95, 0.15);
  z-index: 1;
}

.step.warn .dot {
  background: var(--warn);
  box-shadow: 0 0 0 3px rgba(217, 119, 6, 0.15);
}

.step.bad .dot {
  background: var(--bad);
  box-shadow: 0 0 0 3px rgba(217, 45, 32, 0.15);
}

.body {
  flex: 1;
  min-width: 0;
}

.row1 {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.stage {
  padding: 1px 8px;
  border-radius: 10px;
  background: #eef5fd;
  border: 1px solid #cfe3f5;
  color: #0b4f8a;
  font-size: 11.5px;
}

.title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
}

/* 时间在前：等宽数字、定宽一列，所有节点的时间上下对齐，扫一眼就能看出先后 */
.at {
  flex: 0 0 148px;
  font-size: 12px;
  color: var(--muted);
  font-family: 'SF Mono', Consolas, monospace;
  font-variant-numeric: tabular-nums;
}

/* 距上一段等了多久：橙字小标签，让「这段有停顿」一眼可见 */
.gap {
  padding: 0 6px;
  border-radius: 8px;
  background: #fff7ed;
  border: 1px solid #fed7aa;
  color: #b45309;
  font-size: 11px;
  font-family: 'SF Mono', Consolas, monospace;
  font-variant-numeric: tabular-nums;
}

.detail {
  margin-top: 6px;
  font-size: 13px;
  line-height: 1.75;
  color: #4b5563;
}

.money {
  margin-top: 4px;
  font-size: 14px;
  font-weight: 600;
  color: var(--brand);
  font-family: 'SF Mono', Consolas, monospace;
}

.money i {
  font-style: normal;
  font-weight: 400;
  font-size: 12px;
  color: var(--muted);
}

.extra {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  margin-top: 7px;
}

.kv {
  font-size: 11.5px;
  color: var(--muted);
  font-family: 'SF Mono', Consolas, monospace;
}

.kv em {
  font-style: normal;
  color: #4b5563;
  margin-left: 4px;
}

.empty {
  padding: 40px 0;
  text-align: center;
  font-size: 13px;
}

@media (max-width: 1280px) {
  .summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
