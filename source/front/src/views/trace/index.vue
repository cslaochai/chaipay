<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import traceApi from '@/api/trace'
import { amount, countryText, currencyText, paymentMethodText, statusText, time, traceExtraLabel, traceExtraValue, traceDetailText } from '@/lib/format'

const route = useRoute()
const keyword = ref(route.query.intentNo || '')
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

/** 状态落色：失败红、进行/待处理橙、其余绿 */
function tone(status) {
  const s = String(status || '')
  if (/(FAIL|REJECT|DECLIN|RETURN|ERROR|VOID)/.test(s)) return 'bad'
  if (/(PENDING|CREATED|AUTHORIZ|WAIT|UNKNOWN|PROCESS|ACTIVE)/.test(s)) return 'warn'
  return 'ok'
}

async function load(no) {
  const value = String(no || keyword.value || '').trim()
  if (!value) {
    ElMessage.warning('请输入交易单号（PAY / CHP 开头）')
    return
  }
  keyword.value = value
  loading.value = true
  try {
    data.value = await traceApi.detail(value)
  } catch {
    data.value = null
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  if (keyword.value) load()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>交易链路</h2>
        <div class="sub">一笔单从受理到出款要过七段：受理、风控、锁汇、通道、请款、清算、出款。哪一段没出现，钱就卡在哪一段之前。</div>
      </div>
    </div>

    <div class="panel">
      <div class="toolbar">
        <el-input
          v-model="keyword"
          clearable
          placeholder="交易单号，如 PAY20261212…"
          style="width: 380px"
          @keyup.enter="load()"
        />
        <el-button :loading="loading" type="primary" @click="load()">查链路</el-button>
        <span class="muted">也可以从「交易」列表点「链路」直接进来</span>
      </div>
    </div>

    <template v-if="intent">
      <div class="panel">
        <div class="panel-title">
          <h3>主单</h3>
          <el-tag :type="intent.status === 'CAPTURED' ? 'success' : (intent.status === 'FAILED' ? 'danger' : 'warning')" effect="light">
            {{ statusText(intent.status) }}
          </el-tag>
        </div>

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
      </div>

      <div class="panel">
        <div class="panel-title">
          <h3>链路时间轴</h3>
          <span class="muted">共 {{ nodes.length }} 个节点 · 已完成 {{ STAGES.filter(s => nodes.some(n => n.stage === s.key)).length }}/{{ STAGES.length }} 段</span>
        </div>

        <ol class="steps">
          <li v-for="(node, i) in nodes" :key="i" :class="['step', tone(node.status)]">
            <div class="dot"></div>
            <div class="body">
              <div class="row1">
                <span class="stage">{{ stageLabel(node.stage) }}</span>
                <span class="title">{{ node.title }}</span>
                <el-tag :type="tone(node.status) === 'bad' ? 'danger' : (tone(node.status) === 'warn' ? 'warning' : 'success')"
                        effect="plain" size="small">{{ statusText(node.status) }}</el-tag>
                <span class="at">{{ node.at }}</span>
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
      </div>
    </template>
  </div>
</template>

<style scoped>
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
  padding: 12px 14px;
  background: #fff;
}

.cell span {
  font-size: 12px;
  color: var(--muted);
}

.cell b {
  font-size: 15px;
  font-weight: 600;
  color: var(--ink);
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

.at {
  margin-left: auto;
  font-size: 12px;
  color: var(--muted);
  font-family: 'SF Mono', Consolas, monospace;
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
  padding: 24px 0;
  text-align: center;
}

@media (max-width: 1280px) {
  .summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
