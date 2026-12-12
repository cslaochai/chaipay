<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import fxApi from '@/api/fx'
import merchantApi from '@/api/merchant'
import { amount, decimals, time, currencyFull, currencyText, fxDealTypeText, intentTail } from '@/lib/format'

const merchants = ref([])
const merchantLoading = ref(false)
const quoting = ref(false)
const quote = ref(null)
const calc = reactive({ amount: 100, result: null, loading: false })

const form = reactive({ merchantNo: 'MERCN0001', baseCurrency: 'USD', quoteCurrency: 'CNY' })

const dealing = ref(false)
const dealAmount = ref(1000)
const deals = ref([])
const positions = ref([])
const gainLosses = ref([])
const settlingNo = ref('')

async function askQuote() {
  quoting.value = true
  try {
    quote.value = await fxApi.quote({ ...form })
    calc.result = null
  } finally {
    quoting.value = false
  }
}

async function convert() {
  if (!quote.value) return
  calc.loading = true
  try {
    const minor = Math.round(Number(calc.amount) * Math.pow(10, decimals(quote.value.baseCurrency)))
    calc.result = await fxApi.convert(quote.value.quoteNo, minor)
  } finally {
    calc.loading = false
  }
}

/** 按锁汇报价成交：价格锁定，T+1 交割 */
async function deal() {
  if (!quote.value) return
  dealing.value = true
  try {
    const minor = Math.round(Number(dealAmount.value) * Math.pow(10, decimals(quote.value.baseCurrency)))
    const created = await fxApi.deal({
      quoteNo: quote.value.quoteNo,
      amountMinor: minor,
      dealType: 'SETTLE'
    })
    ElMessage.success(`已成交 ${created.dealNo}，起息日 ${created.valueDate}`)
    quote.value = null
    calc.result = null
    await loadBooks()
  } finally {
    dealing.value = false
  }
}

/** 交割：两币种互相划付，记复式账、动头寸、确认损益 */
async function settle(row) {
  settlingNo.value = row.dealNo
  try {
    const done = await fxApi.settle(row.dealNo)
    ElMessage.success(`交割完成，记账凭证 ${done.voucherNo}`)
    await loadBooks()
  } finally {
    settlingNo.value = ''
  }
}

async function loadBooks() {
  const [d, p, g] = await Promise.all([fxApi.deals(20), fxApi.positions(), fxApi.gainLoss(20)])
  deals.value = d
  positions.value = p
  gainLosses.value = g
}

async function searchMerchants(keyword = '') {
  merchantLoading.value = true
  try {
    merchants.value = await merchantApi.options(keyword, 20)
  } finally {
    merchantLoading.value = false
  }
}

function dealStatusType(status) {
  if (status === 'SUCCESS') return 'success'
  if (status === 'FAILED' || status === 'REVERSED') return 'danger'
  return 'warning'
}

function dealStatusText(status) {
  return { PENDING: '待交割', SUCCESS: '已交割', FAILED: '失败', REVERSED: '已冲正' }[status] || status
}

onMounted(async () => {
  await searchMerchants(form.merchantNo)
  await loadBooks()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>汇率与换汇</h2>
        <p class="sub">锁汇报价 → 成交 → 交割 → 头寸与损益，四步走完才是一笔完整的外汇业务</p>
      </div>
      <el-button @click="loadBooks">刷新账簿</el-button>
    </div>

    <div class="cols">
      <div class="panel">
        <div class="panel-title"><h3>申请锁汇报价</h3></div>
        <el-form label-width="100px">
          <el-form-item label="商户">
            <el-select v-model="form.merchantNo" filterable remote reserve-keyword
              :remote-method="searchMerchants" :loading="merchantLoading"
              placeholder="输入商户号/名称检索" style="width: 100%">
              <el-option v-for="m in merchants" :key="m.merchantNo" :label="`${m.name} (${m.merchantNo})`" :value="m.merchantNo" />
            </el-select>
          </el-form-item>
          <el-form-item label="货币对">
            <div class="toolbar">
              <el-select v-model="form.baseCurrency" style="width: 140px">
                <el-option v-for="c in ['USD', 'EUR', 'GBP', 'JPY', 'HKD', 'SGD', 'THB', 'MYR', 'AUD']" :key="c" :label="currencyFull(c)" :value="c" />
              </el-select>
              <span class="muted">兑</span>
              <el-select v-model="form.quoteCurrency" style="width: 140px">
                <el-option v-for="c in ['CNY', 'USD', 'EUR', 'GBP', 'SGD', 'HKD', 'JPY']" :key="c" :label="currencyFull(c)" :value="c" />
              </el-select>
              <el-button v-perm="'fx:quote'" type="primary" :loading="quoting" @click="askQuote">报价</el-button>
            </div>
          </el-form-item>
        </el-form>

        <div v-if="quote" class="quote-card">
          <div class="quote-no">{{ quote.quoteNo }}</div>
          <div class="quote-grid">
            <div>
              <div class="lbl">中间价</div>
              <div class="val">{{ quote.midRate }}</div>
            </div>
            <div>
              <div class="lbl">客户价</div>
              <div class="val accent">{{ quote.clientRate }}</div>
            </div>
            <div>
              <div class="lbl">点差</div>
              <div class="val">{{ quote.spreadBps }} bps</div>
            </div>
          </div>
          <div class="hint">有效至 {{ time(quote.expiresAt) }}</div>
        </div>
      </div>

      <div class="panel">
        <div class="panel-title"><h3>换算与点差</h3></div>
        <template v-if="quote">
          <div class="toolbar">
            <el-input-number v-model="calc.amount" :min="0.01" :precision="2" :step="10" style="width: 160px" />
            <span class="muted">{{ currencyFull(quote.baseCurrency) }}</span>
            <el-button :loading="calc.loading" @click="convert">换算</el-button>
          </div>

          <div v-if="calc.result" class="result">
            <div class="result-row">
              <span>商户实得</span>
              <span class="num strong">{{ amount(calc.result.quoteAmountMinor, calc.result.quoteCurrency) }} {{ currencyText(calc.result.quoteCurrency) }}</span>
            </div>
            <div class="result-row">
              <span>按中间价应得</span>
              <span class="num">{{ amount(calc.result.midAmountMinor, calc.result.quoteCurrency) }} {{ currencyText(calc.result.quoteCurrency) }}</span>
            </div>
            <div class="result-row">
              <span>点差收入</span>
              <span class="num accent">{{ amount(calc.result.spreadIncomeMinor, calc.result.quoteCurrency) }} {{ currencyText(calc.result.quoteCurrency) }}</span>
            </div>
          </div>

          <div class="deal-box">
            <div class="lbl">按此价格成交</div>
            <div class="toolbar" style="margin-top: 8px">
              <el-input-number v-model="dealAmount" :min="1" :step="100" style="width: 160px" />
              <span class="muted">{{ currencyFull(quote.baseCurrency) }}</span>
              <el-button v-perm="'fx:deal'" type="primary" :loading="dealing" @click="deal">成交</el-button>
            </div>
            <div class="hint">成交后价格锁定，起息日 T+1，需再做一次交割资金才真正划付</div>
          </div>
        </template>
        <div v-else class="empty">先申请一张锁汇报价，再换算或成交</div>
      </div>
    </div>

    <div class="panel section">
      <div class="panel-title">
        <h3>成交与交割</h3>
        <span class="muted small">成交不等于到账，交割才记复式账、动头寸</span>
      </div>
      <el-table :data="deals" size="small" empty-text="暂无成交">
        <el-table-column prop="dealNo" label="成交号" min-width="190">
          <template #default="{ row }"><span class="mono">{{ row.dealNo }}</span></template>
        </el-table-column>
        <el-table-column label="类型" width="80">
          <template #default="{ row }">{{ fxDealTypeText(row.dealType) }}</template>
        </el-table-column>
        <el-table-column label="货币对" width="120">
          <template #default="{ row }">{{ row.baseCurrency }}→{{ row.quoteCurrency }}</template>
        </el-table-column>
        <el-table-column label="卖出" min-width="120" align="right">
          <template #default="{ row }">
            <span class="num">{{ amount(row.amountMinor, row.baseCurrency) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="买入" min-width="120" align="right">
          <template #default="{ row }">
            <span class="num">{{ amount(row.convertedMinor, row.quoteCurrency) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="rate" label="成交汇率" width="110" align="right" />
        <el-table-column prop="valueDate" label="起息日" width="110" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="dealStatusType(row.status)">{{ dealStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'PENDING'"
              v-perm="'fx:deal'"
              link
              type="primary"
              :loading="settlingNo === row.dealNo"
              @click="settle(row)"
            >交割</el-button>
            <span v-else class="muted small">{{ row.voucherNo || '—' }}</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="cols section">
      <div class="panel">
        <div class="panel-title"><h3>当日外汇头寸</h3></div>
        <el-table :data="positions" size="small" empty-text="暂无头寸，交割后生成">
          <el-table-column prop="currency" label="币种" width="90" />
          <el-table-column label="多头" align="right">
            <template #default="{ row }"><span class="num">{{ amount(row.longMinor, row.currency) }}</span></template>
          </el-table-column>
          <el-table-column label="空头" align="right">
            <template #default="{ row }"><span class="num">{{ amount(row.shortMinor, row.currency) }}</span></template>
          </el-table-column>
          <el-table-column label="净敞口" align="right">
            <template #default="{ row }">
              <span class="num" :class="row.netMinor < 0 ? 'neg' : ''">{{ amount(row.netMinor, row.currency) }}</span>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div class="panel">
        <div class="panel-title"><h3>汇兑损益</h3></div>
        <el-table :data="gainLosses" size="small" empty-text="暂无损益记录">
          <el-table-column prop="glNo" label="损益号" min-width="180">
            <template #default="{ row }"><span class="mono">{{ row.glNo }}</span></template>
          </el-table-column>
          <el-table-column prop="bizDate" label="业务日" width="110" />
          <el-table-column prop="currency" label="币种" width="80" />
          <el-table-column label="点差收益" align="right">
            <template #default="{ row }">
              <span class="num ok">{{ amount(row.gainMinor, row.currency) }}</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<style scoped>
.sub {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--muted);
}

.cols {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
}

.section {
  margin-top: 16px;
}

.quote-card {
  margin-top: 8px;
  padding: 14px 16px;
  background: #f6f9ff;
  border: 1px solid #dbe6fb;
  border-radius: 8px;
}

.quote-no {
  font-family: 'SF Mono', Consolas, monospace;
  font-size: 12px;
  color: var(--muted);
}

.quote-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  margin-top: 10px;
}

.lbl {
  font-size: 12px;
  color: var(--muted);
}

.val {
  font-size: 18px;
  font-weight: 600;
  font-family: 'SF Mono', Consolas, monospace;
  margin-top: 2px;
}

.accent {
  color: var(--brand);
}

.ok {
  color: var(--ok);
}

.neg {
  color: var(--bad);
}

.result {
  margin-top: 18px;
}

.result-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px dashed var(--line);
}

.strong {
  font-weight: 700;
}

.deal-box {
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid var(--line);
}

.empty {
  padding: 40px 0;
  text-align: center;
  color: var(--muted);
  font-size: 13px;
}

.mono {
  font-family: 'SF Mono', Consolas, monospace;
  font-size: 12px;
}

.small {
  font-size: 12px;
}
</style>