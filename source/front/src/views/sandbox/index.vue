<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import sandboxApi from '@/api/sandbox'
import { countryText, currencyFull } from '@/lib/format'

const router = useRouter()
const options = ref(null)
const loading = ref(false)
const resp = ref(null)
const error = ref('')

const form = reactive({
  merchantNo: '',
  outTradeNo: '',
  amount: '128.50',
  currency: 'USD',
  settleCurrency: 'CNY',
  country: 'US',
  cardBin: '424242',
  paymentMethod: 'CARD',
  strategy: 'BALANCED',
  autoCapture: false,
  autoRetry: true
})

/** 响应里的关键字段单独提出来，其余按原样铺开，方便对着协议核对 */
const KEY_FIELDS = ['out_trade_no', 'trade_no', 'trade_status', 'amount', 'currency',
  'settle_amount', 'settle_currency', 'fx_rate', 'fx_quote_no', 'channel_code', 'fail_reason', 'sign_verified']

function valueOf(key) {
  return resp.value ? resp.value[key] : null
}

async function submit() {
  if (!form.merchantNo) {
    ElMessage.warning('请选择商户')
    return
  }
  if (!form.amount || Number(form.amount) <= 0) {
    ElMessage.warning('请输入大于 0 的金额')
    return
  }
  loading.value = true
  error.value = ''
  resp.value = null
  try {
    resp.value = await sandboxApi.crossBorder({
      merchantNo: form.merchantNo,
      outTradeNo: form.outTradeNo || null,
      amount: String(form.amount),
      currency: form.currency,
      settleCurrency: form.settleCurrency,
      country: form.country,
      cardBin: form.cardBin,
      paymentMethod: form.paymentMethod,
      strategy: form.strategy,
      autoCapture: form.autoCapture,
      autoRetry: form.autoRetry
    })
  } catch (e) {
    error.value = e?.message || '调用失败'
  } finally {
    loading.value = false
  }
}

function openTrace() {
  const intentNo = valueOf('trade_no')
  if (!intentNo) return
  router.push({ path: '/trace', query: { intentNo } })
}

function resetOrderNo() {
  form.outTradeNo = ''
}

onMounted(async () => {
  options.value = await sandboxApi.options()
  if (options.value?.merchants?.length) {
    form.merchantNo = options.value.merchants[0].merchantNo
    form.country = options.value.merchants[0].country || 'US'
  }
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>跨境联调台</h2>
        <div class="sub">
          用真实的商户侧 SDK 代签一笔下单请求，走开放平台协议（RSA2 签名 → 验签 → 落支付单），
          造出来的单可以直接跳「交易链路」看后面几段怎么走。
        </div>
      </div>
    </div>

    <div class="panel">
      <div class="proto">
        <div><span>app_id</span><b class="mono">{{ options?.appId || '-' }}</b></div>
        <div><span>method</span><b class="mono">chaipay.trade.crossborder.precreate</b></div>
        <div><span>入口</span><b class="mono">{{ options?.gatewayUrl || '-' }}</b></div>
        <div><span>通道状态</span><b>{{ options?.enabled ? '已启用' : '未启用（配置里关掉了）' }}</b></div>
      </div>
    </div>

    <div class="cols">
      <div class="panel">
        <div class="panel-title"><h3>下单参数</h3></div>
        <el-form label-width="96px">
          <el-form-item label="商户">
            <el-select v-model="form.merchantNo" filterable placeholder="选择商户" style="width: 100%">
              <el-option
                v-for="m in (options?.merchants || [])"
                :key="m.merchantNo"
                :label="`${m.name}（${m.merchantNo}）`"
                :value="m.merchantNo"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="商户订单号">
            <div class="toolbar" style="width: 100%">
              <el-input v-model="form.outTradeNo" placeholder="留空自动生成" style="flex: 1" />
              <el-button @click="resetOrderNo">重生成</el-button>
            </div>
          </el-form-item>
          <el-form-item label="交易金额">
            <div class="toolbar" style="width: 100%">
              <el-input v-model="form.amount" placeholder="主单位，如 128.50" style="width: 160px" />
              <el-select v-model="form.currency" style="width: 160px">
                <el-option v-for="c in (options?.currencies || [])" :key="c" :label="currencyFull(c)" :value="c" />
              </el-select>
            </div>
          </el-form-item>
          <el-form-item label="结算币种">
            <el-select v-model="form.settleCurrency" style="width: 100%">
              <el-option v-for="c in (options?.currencies || [])" :key="c" :label="currencyFull(c)" :value="c" />
            </el-select>
            <div class="hint">与交易币种不同时，受理阶段自动按当前报价锁汇</div>
          </el-form-item>
          <el-form-item label="发生国家">
            <el-select v-model="form.country" filterable style="width: 100%">
              <el-option v-for="c in ['US', 'GB', 'DE', 'FR', 'JP', 'HK', 'SG', 'TH', 'MY', 'ID', 'AE', 'AU', 'BR', 'MX']"
                         :key="c" :label="countryText(c)" :value="c" />
            </el-select>
          </el-form-item>
          <el-form-item label="支付方式">
            <el-radio-group v-model="form.paymentMethod">
              <el-radio-button v-for="m in (options?.methods || ['CARD'])" :key="m" :value="m">{{ m }}</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="卡 BIN">
            <el-select v-model="form.cardBin" allow-create filterable style="width: 100%">
              <el-option v-for="b in (options?.cardBins || [])" :key="b" :label="b" :value="b" />
            </el-select>
            <div class="hint">决定风控档位与路由偏好，换一个 BIN 结果会不一样</div>
          </el-form-item>
          <el-form-item label="路由策略">
            <el-select v-model="form.strategy" style="width: 100%">
              <el-option v-for="s in (options?.strategies || [])" :key="s" :label="s" :value="s" />
            </el-select>
          </el-form-item>
          <el-form-item label="后续动作">
            <el-checkbox v-model="form.autoCapture">受理即请款</el-checkbox>
            <el-checkbox v-model="form.autoRetry">失败换通道重试</el-checkbox>
          </el-form-item>
          <el-form-item label=" ">
            <el-button :loading="loading" style="width: 100%" type="primary" @click="submit">签名并下单</el-button>
          </el-form-item>
        </el-form>
      </div>

      <div class="panel">
        <div class="panel-title">
          <h3>网关响应</h3>
          <el-button v-if="valueOf('trade_no')" link type="primary" @click="openTrace">查看这笔单的链路 →</el-button>
        </div>

        <div v-if="error" class="fail">{{ error }}</div>

        <template v-if="resp">
          <div class="result-head">
            <span :class="['badge', resp.code === '10000' ? 'ok' : 'bad']">{{ resp.code }}</span>
            <span class="muted">{{ resp.msg }}</span>
            <span v-if="resp.sign_verified" class="badge sign">平台签名已验</span>
          </div>

          <div class="kv-grid">
            <div v-for="k in KEY_FIELDS" :key="k" class="kv-cell">
              <span>{{ k }}</span>
              <b class="mono">{{ resp[k] === undefined || resp[k] === null || resp[k] === '' ? '-' : resp[k] }}</b>
            </div>
          </div>

          <div class="raw-title">完整响应</div>
          <pre class="raw">{{ JSON.stringify(resp, null, 2) }}</pre>
        </template>

        <div v-else-if="!error" class="empty muted">
          还没有下单。左边选好商户和金额，点「签名并下单」，这里会显示网关返回的贸易单号、锁定汇率和通道。
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.proto {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 28px;
  font-size: 13px;
}

.proto div {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.proto span {
  flex: 0 0 72px;
  color: var(--muted);
}

.proto b {
  font-weight: 500;
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cols {
  display: grid;
  grid-template-columns: minmax(420px, 5fr) minmax(0, 6fr);
  gap: 16px;
  align-items: start;
}

.mono {
  font-family: 'SF Mono', Consolas, monospace;
}

.hint {
  font-size: 12px;
  color: var(--muted);
  line-height: 1.6;
  margin-top: 2px;
}

.result-head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--line);
}

.badge {
  padding: 1px 9px;
  border-radius: 10px;
  font-size: 11.5px;
  font-family: 'SF Mono', Consolas, monospace;
}

.badge.ok {
  background: #e8f7ee;
  border: 1px solid #bfe8d0;
  color: var(--ok);
}

.badge.bad {
  background: #fdeceb;
  border: 1px solid #f6c8c4;
  color: var(--bad);
}

.badge.sign {
  background: #eef5fd;
  border: 1px solid #cfe3f5;
  color: var(--brand);
  font-family: inherit;
}

.kv-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 1px;
  margin-top: 14px;
  border: 1px solid var(--line);
  border-radius: 6px;
  overflow: hidden;
  background: var(--line);
}

.kv-cell {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 9px 12px;
  background: #fff;
  font-size: 13px;
}

.kv-cell span {
  color: var(--muted);
  font-size: 12px;
  flex-shrink: 0;
}

.kv-cell b {
  font-weight: 500;
  color: var(--ink);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.raw-title {
  margin: 16px 0 6px;
  font-size: 12px;
  color: var(--muted);
}

.raw {
  margin: 0;
  padding: 12px 14px;
  max-height: 300px;
  overflow: auto;
  background: #f7fafd;
  border: 1px solid var(--line);
  border-radius: 6px;
  font-family: 'SF Mono', Consolas, monospace;
  font-size: 12px;
  line-height: 1.7;
  color: #33475b;
}

.fail {
  padding: 12px 14px;
  border-radius: 6px;
  background: #fdeceb;
  border: 1px solid #f6c8c4;
  color: var(--bad);
  font-size: 13px;
  line-height: 1.7;
}

.empty {
  padding: 36px 12px;
  text-align: center;
  line-height: 1.8;
  font-size: 13px;
}

@media (max-width: 1400px) {
  .cols {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>