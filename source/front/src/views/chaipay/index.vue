<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import chaipayApi from '@/api/chaipay'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { amount, decimals, statusText, statusType, time } from '@/lib/format'

const list = ref([])
const loading = ref(false)
const current = ref(null)
const busy = ref(false)
const { page, size, total, rows } = usePager(list)

const form = reactive({
  merchantNo: 'MERUS0001',
  orderNo: '',
  amount: 19.99,
  currency: 'USD',
  country: 'US',
  subject: ''
})

const currencies = ['USD', 'CNY', 'EUR', 'GBP', 'HKD', 'SGD', 'JPY']

const refundForm = reactive({ amount: 0, reason: '', working: false })
const billDialog = reactive({ open: false, loading: false, date: today(), csv: '' })

function today() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

const refundable = computed(() => {
  const c = current.value
  if (!c) return 0
  return c.amountMinor - c.refundedAmountMinor
})

async function load() {
  loading.value = true
  try {
    list.value = await chaipayApi.trades(60)
    if (!current.value && list.value.length) current.value = list.value[0]
  } finally {
    loading.value = false
  }
}

async function precreate() {
  if (!form.orderNo) form.orderNo = 'CHP-' + Date.now()
  busy.value = true
  try {
    const minor = Math.round(Number(form.amount) * Math.pow(10, decimals(form.currency)))
    const vo = await chaipayApi.precreate({
      merchantNo: form.merchantNo,
      orderNo: form.orderNo,
      amountMinor: minor,
      currency: form.currency,
      country: form.country,
      subject: form.subject || undefined
    })
    current.value = vo
    await load()
    ElMessage.success('已出码，等待买家付款')
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

/**
 * 买家付款。真实环境是买家钱包调网关，控制台只是代替买家点一下：
 * 网关只校验 trade_no 存在，不需要商户签名，所以能直接打 /openapi。
 */
async function payAsBuyer() {
  if (!current.value?.tradeNo) return
  busy.value = true
  try {
    const body = new URLSearchParams({ trade_no: current.value.tradeNo, buyer_id: '2088000001' })
    const resp = await fetch('/openapi/chaipay/trade/fastpay', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body
    })
    const data = await resp.json()
    if (data.code !== '10000') {
      ElMessage.error('网关拒绝付款：' + (data.msg || data.code))
      return
    }
    ElMessage.success('买家已付款，等待异步通知入账')
    // 通知是异步的，等一拍再查；通知丢了这个查单也能补入账
    await new Promise((r) => setTimeout(r, 2000))
    await queryTrade()
  } catch (e) {
    ElMessage.error('付款失败：' + e.message)
  } finally {
    busy.value = false
  }
}

async function queryTrade() {
  if (!current.value) return
  busy.value = true
  try {
    current.value = await chaipayApi.query(current.value.intentNo)
    await load()
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

async function closeTrade() {
  if (!current.value) return
  try {
    await ElMessageBox.confirm('关单后买家无法再付款，确认关闭这笔交易？', '关闭交易', { type: 'warning' })
  } catch {
    return
  }
  busy.value = true
  try {
    current.value = await chaipayApi.close(current.value.intentNo)
    await load()
    ElMessage.success('已关单')
  } catch (e) {
    // 拦截器已提示
  } finally {
    busy.value = false
  }
}

function prepareRefund() {
  refundForm.amount = Number(amount(refundable.value, current.value?.currency).replace(/,/g, ''))
  refundForm.reason = ''
}

async function doRefund() {
  const c = current.value
  if (!c) return
  const minor = Math.round(Number(refundForm.amount) * Math.pow(10, decimals(c.currency)))
  if (minor <= 0 || minor > refundable.value) {
    ElMessage.warning('退款金额需大于 0 且不超过可退余额')
    return
  }
  refundForm.working = true
  try {
    current.value = await chaipayApi.refund(c.intentNo, { amountMinor: minor, reason: refundForm.reason || '收银员退款' })
    await load()
    ElMessage.success('渠道已退款，本地已冲账')
  } catch (e) {
    // 拦截器已提示
  } finally {
    refundForm.working = false
  }
}

async function loadBill() {
  billDialog.loading = true
  try {
    billDialog.csv = await chaipayApi.bill(billDialog.date)
  } catch (e) {
    billDialog.csv = ''
    ElMessage.error('拉取账单失败：' + e.message)
  } finally {
    billDialog.loading = false
  }
}

function openBill() {
  billDialog.date = today()
  billDialog.csv = ''
  billDialog.open = true
  loadBill()
}

function openCashier() {
  if (!current.value?.cashierUrl) return
  window.open(current.value.cashierUrl, '_blank')
}

function pick(row) {
  current.value = row
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>财付宝支付</h2>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent label-width="76px" size="small">
          <el-form-item label="商户号">
            <el-input v-model="form.merchantNo" style="width: 150px" />
          </el-form-item>
          <el-form-item label="订单号">
            <el-input v-model="form.orderNo" placeholder="留空自动生成" style="width: 200px" />
          </el-form-item>
          <el-form-item label="金额">
            <el-input v-model.number="form.amount" min="0.01" style="width: 130px" type="number" />
          </el-form-item>
          <el-form-item label="币种">
            <el-select v-model="form.currency" style="width: 100px">
              <el-option v-for="c in currencies" :key="c" :label="c" :value="c" />
            </el-select>
          </el-form-item>
          <el-form-item label="国家">
            <el-input v-model="form.country" style="width: 90px" />
          </el-form-item>
          <el-form-item label="标题">
            <el-input v-model="form.subject" placeholder="可选" style="width: 180px" />
          </el-form-item>
          <el-form-item>
            <el-button v-perm="'chaipay:operate'" type="primary" :loading="busy" @click="precreate">下单出码</el-button>
          </el-form-item>
        </el-form>
        <div class="query-actions">
          <el-button size="small" @click="openBill">拉取对账单</el-button>
          <el-button size="small" :loading="loading" @click="load">刷新</el-button>
        </div>
      </div>
    </el-card>

    <el-row :gutter="12" style="margin-top: 12px">
      <el-col :span="9">
        <div class="panel">
          <div class="panel-title">
            <h3>当前交易</h3>
            <el-tag v-if="current" size="small" :type="statusType(current.status)" effect="plain">
              {{ statusText(current.status) }}
            </el-tag>
          </div>

          <template v-if="current">
            <div class="kv">
              <div class="k">平台单号</div>
              <div class="v mono">{{ current.intentNo }}</div>
            </div>
            <div class="kv">
              <div class="k">网关交易号</div>
              <div class="v mono">{{ current.tradeNo }}</div>
            </div>
            <div class="kv">
              <div class="k">金额</div>
              <div class="v">{{ amount(current.amountMinor, current.currency) }} {{ current.currency }}</div>
            </div>
            <div class="kv">
              <div class="k">已退</div>
              <div class="v">{{ amount(current.refundedAmountMinor, current.currency) }} {{ current.currency }}</div>
            </div>
            <div class="kv">
              <div class="k">支付核心状态</div>
              <div class="v">
                <el-tag size="small" :type="statusType(current.intentStatus)" effect="plain">
                  {{ statusText(current.intentStatus) }}
                </el-tag>
              </div>
            </div>
            <div class="kv">
              <div class="k">买家</div>
              <div class="v">{{ current.buyerId || '-' }}</div>
            </div>
            <div class="kv">
              <div class="k">付款时间</div>
              <div class="v">{{ time(current.paidAt) }}</div>
            </div>
            <div class="kv">
              <div class="k">创建时间</div>
              <div class="v">{{ time(current.createdAt) }}</div>
            </div>

            <div class="panel-title" style="margin-top: 14px">
              <h3>码串</h3>
            </div>
            <div class="code-box">{{ current.qrCode || '-' }}</div>

            <div class="toolbar" style="margin-top: 14px">
              <el-button v-perm="'chaipay:operate'" size="small" :disabled="current.status !== 'WAIT_BUYER_PAY'" :loading="busy" @click="payAsBuyer">
                买家付款
              </el-button>
              <el-button size="small" @click="openCashier">打开收银台</el-button>
              <el-button size="small" :loading="busy" @click="queryTrade">主动查单</el-button>
              <el-button v-perm="'chaipay:operate'" size="small" :disabled="current.status !== 'WAIT_BUYER_PAY'" @click="closeTrade">关单</el-button>
            </div>

            <div class="panel-title" style="margin-top: 14px">
              <h3>退款</h3>
            </div>
            <el-form :inline="true" size="small">
              <el-form-item label="金额">
                <el-input v-model.number="refundForm.amount" type="number" style="width: 120px" />
              </el-form-item>
              <el-form-item label="原因">
                <el-input v-model="refundForm.reason" placeholder="可选" style="width: 150px" />
              </el-form-item>
              <el-form-item>
                <el-button type="warning" plain :loading="refundForm.working" @click="prepareRefund">带出可退额</el-button>
                <el-button v-perm="'refund:create'" type="danger" plain :loading="refundForm.working" :disabled="!refundable" @click="doRefund">
                  发起退款
                </el-button>
              </el-form-item>
            </el-form>
          </template>
        </div>
      </el-col>

      <el-col :span="15">
        <el-card class="table-card" shadow="never">
          <div class="card-head">
            <h3>交易流水</h3>
            <span class="hint">共 {{ total }} 笔</span>
          </div>
          <el-table :data="rows" :highlight-current-row="true" size="small" stripe>
            <el-table-column class-name="font-mono" label="平台单号" width="200">
              <template #default="{ row }"><span class="mono">{{ row.intentNo }}</span></template>
            </el-table-column>
            <el-table-column class-name="font-mono" label="网关交易号" width="190">
              <template #default="{ row }"><span class="mono">{{ row.tradeNo }}</span></template>
            </el-table-column>
            <el-table-column label="状态" width="110">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)" effect="plain">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column align="right" label="金额" width="120">
              <template #default="{ row }">{{ amount(row.amountMinor, row.currency) }} {{ row.currency }}</template>
            </el-table-column>
            <el-table-column label="核心状态" width="110">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.intentStatus)" effect="plain">{{ statusText(row.intentStatus) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="150">
              <template #default="{ row }">{{ time(row.createdAt) }}</template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="70">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="pick(row)">查看</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <el-pagination
              v-model:current-page="page"
              v-model:page-size="size"
              :page-sizes="PAGE_SIZES"
              :total="total"
              background
              layout="total, sizes, prev, pager, next, jumper"
            />
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-dialog v-model="billDialog.open" title="财付宝对账单" width="720px">
      <div class="toolbar" style="margin-bottom: 10px">
        <el-date-picker v-model="billDialog.date" type="date" value-format="YYYY-MM-DD" size="small" style="width: 160px" />
        <el-button size="small" :loading="billDialog.loading" @click="loadBill">重新拉取</el-button>
      </div>
      <el-input v-model="billDialog.csv" type="textarea" :rows="16" readonly class="mono" />
    </el-dialog>
  </div>
</template>

<style scoped>
.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
}

.code-box {
  padding: 10px 12px;
  background: #f6f8fb;
  border: 1px solid var(--line);
  border-radius: 6px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  word-break: break-all;
  color: #334155;
}
</style>
