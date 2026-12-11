<script setup>
import { ref, reactive, onMounted } from 'vue'
import api from '@/api'
import merchantApi from '@/api/merchant'
import { amount, decimals, time, currencyFull, currencyText, intentTail } from '@/lib/format'

const merchants = ref([])
const merchantLoading = ref(false)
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

/** 万级商户不走全量下拉，输入关键字远程取前 20 条 */
async function searchMerchants(keyword = '') {
  merchantLoading.value = true
  try {
    merchants.value = await merchantApi.options(keyword, 20)
  } finally {
    merchantLoading.value = false
  }
}

onMounted(async () => {
  await searchMerchants(form.merchantNo)
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>汇率与锁汇</h2>
      </div>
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
          <div class="quote-no">{{ intentTail(quote.quoteNo) }}</div>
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

