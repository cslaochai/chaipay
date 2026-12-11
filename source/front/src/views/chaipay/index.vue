<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import chaipayApi from '@/api/chaipay'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { amount, decimals, statusText, statusType, time, currencyText, currencyFull, intentTail } from '@/lib/format'

const list = ref([])
const loading = ref(false)
const statusFilter = ref('')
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
    const all = await chaipayApi.trades(60)
    list.value = statusFilter.value ? all.filter(r => r.status === statusFilter.value) : all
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
        <h2>财付宝交易</h2>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent size="small">
          <el-form-item label="状态">
            <el-select v-model="statusFilter" clearable placeholder="全部" style="width: 140px" @change="load">
              <el-option v-for="s in ['WAIT_BUYER_PAY', 'SUCCESS', 'CLOSED', 'REFUNDED']" :key="s" :label="statusText(s)" :value="s" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="load">查询</el-button>
            <el-button @click="statusFilter = ''; load()">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="query-actions">
          <el-button size="small" @click="openBill">拉取对账单</el-button>
          <el-button size="small" :loading="loading" @click="load">刷新</el-button>
        </div>
      </div>
    </el-card>

    <el-row :gutter="12" style="margin-top: 12px">
      <el-col :span="24">
        <el-card class="table-card" shadow="never">
          <div class="card-head">
            <h3>交易流水</h3>
            <span class="hint">共 {{ total }} 笔</span>
          </div>
          <el-table :data="rows" :highlight-current-row="true" size="small" stripe>
            <el-table-column class-name="font-mono" label="平台单号" width="150">
              <template #default="{ row }">
                <el-tooltip :content="row.intentNo" placement="top">
                  <span class="mono">{{ intentTail(row.intentNo) }}</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column class-name="font-mono" label="网关交易号" width="150">
              <template #default="{ row }">
                <el-tooltip :content="row.tradeNo" placement="top">
                  <span class="mono">{{ intentTail(row.tradeNo) }}</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="110">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)" effect="plain">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column align="right" label="金额" width="150">
              <template #default="{ row }">
                <span class="num">{{ amount(row.amountMinor, row.currency) }}</span>
                <span class="muted"> {{ currencyText(row.currency) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="核心状态" width="110">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.intentStatus)" effect="plain">{{ statusText(row.intentStatus) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="150">
              <template #default="{ row }">{{ time(row.createdAt) }}</template>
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
      <el-form label-width="72px" size="small">
        <el-form-item label="对账日">
          <el-date-picker v-model="billDialog.date" type="date" value-format="YYYY-MM-DD" size="small" style="width: 170px" />
        </el-form-item>
      </el-form>
      <el-input v-model="billDialog.csv" type="textarea" :rows="16" readonly class="mono" />
      <template #footer>
        <el-button size="small" :loading="billDialog.loading" @click="loadBill">重新拉取</el-button>
        <el-button size="small" @click="billDialog.open = false">关闭</el-button>
      </template>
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
