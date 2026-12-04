<script setup>
import { ref, reactive, onMounted } from 'vue'
import api from '@/api'
import { amount, decimals, time } from '@/lib/format'

const merchants = ref([])
const quoting = ref(false)
const quote = ref(null)
const calc = reactive({ amount: 100, result: null, loading: false })

const form = reactive({ merchantNo: 'MERCN0001', baseCurrency: 'USD', quoteCurrency: 'CNY' })

async function askQuote() {
  quoting.value = true
  try {
    quote.value = await api.quote({ ...form })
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
    calc.result = await api.convert(quote.value.quoteNo, minor)
  } finally {
    calc.loading = false
  }
}

onMounted(async () => {
  merchants.value = await api.merchants()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>汇率与锁汇</h2>
        <div class="sub">中间价加固定点差报价给商户，报价在有效期内锁定；点差就是这笔换汇的毛利</div>
      </div>
    </div>

    <div class="cols">
      <div class="panel">
        <div class="panel-title"><h3>申请锁汇报价</h3></div>
        <el-form label-width="100px">
          <el-form-item label="商户">
            <el-select v-model="form.merchantNo" style="width: 100%">
              <el-option v-for="m in merchants" :key="m.merchantNo" :label="`${m.name} (${m.merchantNo})`" :value="m.merchantNo" />
            </el-select>
          </el-form-item>
          <el-form-item label="货币对">
            <div class="toolbar">
              <el-select v-model="form.baseCurrency" style="width: 110px">
                <el-option v-for="c in ['USD', 'EUR', 'GBP', 'JPY', 'HKD', 'SGD', 'THB', 'MYR', 'AUD']" :key="c" :label="c" :value="c" />
              </el-select>
              <span class="muted">兑</span>
              <el-select v-model="form.quoteCurrency" style="width: 110px">
                <el-option v-for="c in ['CNY', 'USD', 'EUR', 'GBP', 'SGD', 'HKD', 'JPY']" :key="c" :label="c" :value="c" />
              </el-select>
              <el-button type="primary" :loading="quoting" @click="askQuote">报价</el-button>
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
          <div class="hint">报价有效至 {{ time(quote.expiresAt) }}，过期后下单会被拒绝，需要重新报价</div>
        </div>
      </div>

      <div class="panel">
        <div class="panel-title"><h3>换算与点差</h3></div>
        <div v-if="!quote" class="hint">先申请一笔报价，再进行换算</div>
        <template v-else>
          <div class="toolbar">
            <el-input-number v-model="calc.amount" :min="0.01" :precision="2" :step="10" style="width: 160px" />
            <span class="muted">{{ quote.baseCurrency }}</span>
            <el-button :loading="calc.loading" @click="convert">换算</el-button>
          </div>

          <div v-if="calc.result" class="result">
            <div class="result-row">
              <span>商户实得</span>
              <span class="num strong">{{ amount(calc.result.quoteAmountMinor, calc.result.quoteCurrency) }} {{ calc.result.quoteCurrency }}</span>
            </div>
            <div class="result-row">
              <span>按中间价应得</span>
              <span class="num">{{ amount(calc.result.midAmountMinor, calc.result.quoteCurrency) }} {{ calc.result.quoteCurrency }}</span>
            </div>
            <div class="result-row">
              <span>点差收入</span>
              <span class="num accent">{{ amount(calc.result.spreadIncomeMinor, calc.result.quoteCurrency) }} {{ calc.result.quoteCurrency }}</span>
            </div>
            <div class="hint">
              客户价低于中间价，差额就是这笔换汇的毛利。注意账务层目前只算不记账：
              要正确入账得拆双币种凭证加过渡科目，取舍写在 docs/ledger.md。
            </div>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>

<style scoped>
.cols {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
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
</style>

