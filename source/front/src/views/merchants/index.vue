<script setup>
import { onMounted, reactive, ref, computed } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import merchantApi from '@/api/merchant'
import api from '@/api'
import refundApi from '@/api/refund'
import PaymentDetailDialog from '@/components/PaymentDetailDialog.vue'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import {
  money, statusText, statusType, time, decimals, riskText, riskType, mccText,
  countryText, currencyFull, percent, intentTail
} from '@/lib/format'

const route = useRoute()
const loading = ref(false)
const list = ref([])
const keyword = ref('')
const tab = ref('payments')

const filter = reactive({ merchantNo: '', country: '', status: '' })

/** 注册地下拉：只列出库里实际有的国家，避免选了查不到 */
const countryOptions = computed(() => {
  const set = new Set(list.value.map(m => m.country).filter(Boolean))
  return [...set].sort().map(c => ({ value: c, label: `${countryText(c)} ${c}` }))
})

const statusOptions = computed(() => {
  const count = s => list.value.filter(m => m.status === s).length
  return [
    { value: 'ACTIVE', label: `启用（${count('ACTIVE')}）` },
    { value: 'SUSPENDED', label: `已停用（${count('SUSPENDED')}）` },
    { value: 'CLOSED', label: `已关闭（${count('CLOSED')}）` }
  ]
})

const listView = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return list.value.filter(m => {
    if (filter.merchantNo && m.merchantNo !== filter.merchantNo) return false
    if (filter.country && m.country !== filter.country) return false
    if (filter.status && m.status !== filter.status) return false
    if (!kw) return true
    return m.merchantNo.toLowerCase().includes(kw)
      || (m.name || '').toLowerCase().includes(kw)
      || String(m.mcc || '').includes(kw)
      || mccText(m.mcc).includes(kw)
  })
})

const { page, size, total, rows } = usePager(listView)

function search() {
  page.value = 1
  load()
}

function reset() {
  keyword.value = ''
  filter.merchantNo = ''
  filter.country = ''
  filter.status = ''
  search()
}

const createDialog = reactive({ open: false, submitting: false })
const createForm = reactive({
  name: '',
  country: 'US',
  settlementCurrency: 'USD',
  mcc: '5411',
  feeRateBps: 250,
  fixedFeeAmount: 0.3,
  riskLevel: 'NORMAL'
})

const feeDialog = reactive({ open: false, submitting: false })
const feeForm = reactive({ merchantNo: '', name: '', feeRateBps: 0, fixedFeeAmount: 0, currency: 'USD' })

const drawer = reactive({ open: false, loading: false, merchant: null, payments: [], refunds: [], disputes: [] })
const payDialog = reactive({ open: false, intentNo: '' })

async function load() {
  loading.value = true
  try {
    let data = await merchantApi.list()
    if (filter.merchantNo) {
      data = data.filter(m => m.merchantNo === filter.merchantNo)
    }
    list.value = data
  } finally {
    loading.value = false
  }
}

function openCreate() {
  createForm.name = ''
  createForm.country = 'US'
  createForm.settlementCurrency = 'USD'
  createForm.mcc = '5411'
  createForm.feeRateBps = 250
  createForm.fixedFeeAmount = 0.3
  createForm.riskLevel = 'NORMAL'
  createDialog.open = true
}

async function submitCreate() {
  if (!createForm.name || !createForm.country || !createForm.settlementCurrency) {
    ElMessage.warning('商户名称、注册国家、结算币种必填')
    return
  }
  createDialog.submitting = true
  try {
    const fixedMinor = Math.round(Number(createForm.fixedFeeAmount || 0) * Math.pow(10, decimals(createForm.settlementCurrency)))
    await merchantApi.create({
      name: createForm.name,
      country: createForm.country,
      settlementCurrency: createForm.settlementCurrency,
      mcc: createForm.mcc,
      feeRateBps: Number(createForm.feeRateBps),
      fixedFeeMinor: fixedMinor,
      riskLevel: createForm.riskLevel
    })
    ElMessage.success('进件成功，商户已启用')
    createDialog.open = false
    await load()
  } finally {
    createDialog.submitting = false
  }
}

function openFee(row) {
  feeForm.merchantNo = row.merchantNo
  feeForm.name = row.name
  feeForm.currency = row.settlementCurrency
  feeForm.feeRateBps = row.feeRateBps
  feeForm.fixedFeeAmount = Number(row.fixedFeeMinor || 0) / Math.pow(10, decimals(row.settlementCurrency))
  feeDialog.open = true
}

async function submitFee() {
  feeDialog.submitting = true
  try {
    const fixedMinor = Math.round(Number(feeForm.fixedFeeAmount || 0) * Math.pow(10, decimals(feeForm.currency)))
    await merchantApi.updateFee(feeForm.merchantNo, Number(feeForm.feeRateBps), fixedMinor)
    ElMessage.success('费率已更新，新交易按新费率计费')
    feeDialog.open = false
    await load()
    if (drawer.open && drawer.merchant) {
      drawer.merchant = await merchantApi.detail(feeForm.merchantNo)
    }
  } finally {
    feeDialog.submitting = false
  }
}

async function toggleStatus(row) {
  const target = row.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE'
  const text = target === 'SUSPENDED'
    ? '停用后该商户不能再进新单（存量退款、清算照常）'
    : '启用后恢复收款'
  await ElMessageBox.confirm(`${text}，确认对「${row.name}」执行？`, '变更商户状态', { type: 'warning' })
  await merchantApi.updateStatus(row.merchantNo, target)
  ElMessage.success(target === 'SUSPENDED' ? '已停用' : '已启用')
  await load()
}

/** 列表上的「交易 / 退款」不再跳页，直接在详情弹框里切到对应页签 */
async function openDetail(row, initialTab = 'payments') {
  tab.value = initialTab
  drawer.open = true
  drawer.loading = true
  drawer.merchant = null
  drawer.payments = []
  drawer.refunds = []
  drawer.disputes = []
  try {
    const [m, payments, refunds, disputes] = await Promise.all([
      merchantApi.detail(row.merchantNo),
      api.payments({ merchantNo: row.merchantNo, limit: 50 }),
      refundApi.list({ merchantNo: row.merchantNo, limit: 50 }),
      api.disputes()
    ])
    drawer.merchant = m
    drawer.payments = payments || []
    drawer.refunds = refunds || []
    drawer.disputes = (disputes || []).filter(d => d.merchantNo === row.merchantNo)
  } finally {
    drawer.loading = false
  }
}

function openPayment(row) {
  payDialog.intentNo = row.intentNo
  payDialog.open = true
}

onMounted(async () => {
  if (route.query.merchantNo) {
    filter.merchantNo = String(route.query.merchantNo)
    keyword.value = filter.merchantNo
  }
  await load()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>商户管理</h2>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button v-perm="'merchant:create'" type="primary" @click="openCreate">新增商户</el-button>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="关键字">
            <el-input v-model="keyword" clearable placeholder="商户号 / 名称 / 行业" style="width: 220px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="注册地">
            <el-select v-model="filter.country" clearable placeholder="全部" style="width: 150px">
              <el-option v-for="c in countryOptions" :key="c.value" :label="c.label" :value="c.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="filter.status" clearable placeholder="全部" style="width: 140px">
              <el-option v-for="s in statusOptions" :key="s.value" :label="s.label" :value="s.value" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="search">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
      </div>
    </el-card>

    <el-card class="table-card" shadow="never">
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column class-name="font-mono" prop="merchantNo" label="商户号" width="150" />
        <el-table-column prop="name" label="商户名称" min-width="200" show-overflow-tooltip />
        <el-table-column label="注册地" width="110">
          <template #default="{ row }">
            {{ countryText(row.country) }}<span class="muted"> {{ row.country }}</span>
          </template>
        </el-table-column>
        <el-table-column label="行业类别" width="150" show-overflow-tooltip>
          <template #default="{ row }">
            {{ mccText(row.mcc) }}<span class="muted"> {{ row.mcc }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结算币种" width="115">
          <template #default="{ row }"><span>{{ currencyFull(row.settlementCurrency) }}</span></template>
        </el-table-column>
        <el-table-column label="手续费率" width="175" align="right">
          <template #default="{ row }">
            <span class="num" :title="`${row.feeRateBps} bps`">{{ percent(row.feeRateBps / 10000) }}</span>
            <span class="muted"> + {{ money(row.fixedFeeMinor, row.settlementCurrency) }}/笔</span>
          </template>
        </el-table-column>
        <el-table-column label="风险等级" width="95">
          <template #default="{ row }">
            <el-tag size="small" :type="riskType(row.riskLevel)" effect="plain">{{ riskText(row.riskLevel) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="进件时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="265">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click.stop="openDetail(row)">详情</el-button>
            <el-button link type="primary" size="small" @click.stop="openDetail(row, 'payments')">交易</el-button>
            <el-button link type="primary" size="small" @click.stop="openDetail(row, 'refunds')">退款</el-button>
            <el-button v-perm="'merchant:edit'" link type="primary" size="small" @click.stop="openFee(row)">费率</el-button>
            <el-button v-perm="'merchant:edit'" link :type="row.status === 'ACTIVE' ? 'danger' : 'success'" size="small"
              @click.stop="toggleStatus(row)">
              {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
            </el-button>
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

    <el-dialog v-model="drawer.open" title="商户详情" width="820px" top="8vh" destroy-on-close>
      <div v-if="drawer.loading" style="padding: 20px"><el-skeleton :rows="8" animated /></div>
      <div v-else-if="drawer.merchant" class="drawer-body">
        <div class="drawer-head">
          <div>
            <div class="drawer-title">{{ drawer.merchant.name }}</div>
            <div class="muted">
              {{ drawer.merchant.merchantNo }} · {{ countryText(drawer.merchant.country) }}
              · {{ currencyFull(drawer.merchant.settlementCurrency) }}
            </div>
          </div>
          <el-tag :type="statusType(drawer.merchant.status)" effect="dark">{{ statusText(drawer.merchant.status) }}</el-tag>
        </div>

        <div class="panel flat">
          <div class="kv">
            <dt>商户号</dt><dd>{{ drawer.merchant.merchantNo }}</dd>
            <dt>注册国家</dt><dd>{{ countryText(drawer.merchant.country) }}（{{ drawer.merchant.country }}）</dd>
            <dt>结算币种</dt><dd>{{ currencyFull(drawer.merchant.settlementCurrency) }}</dd>
            <dt>行业类别</dt><dd>{{ mccText(drawer.merchant.mcc) }}<span class="muted"> {{ drawer.merchant.mcc || '' }}</span></dd>
            <dt>手续费率</dt><dd>{{ percent(drawer.merchant.feeRateBps / 10000) }} + {{ money(drawer.merchant.fixedFeeMinor, drawer.merchant.settlementCurrency) }}/笔<span class="muted">（{{ drawer.merchant.feeRateBps }} bps）</span></dd>
            <dt>风险等级</dt><dd>{{ riskText(drawer.merchant.riskLevel) }}</dd>
            <dt>进件时间</dt><dd>{{ time(drawer.merchant.createdAt) }}</dd>
            <dt>近 50 笔交易</dt><dd>{{ drawer.payments.length }} 笔</dd>
            <dt>拒付记录</dt><dd>{{ drawer.disputes.length }} 笔</dd>
          </div>
        </div>

        <el-tabs v-model="tab" style="margin-top: 12px">
          <el-tab-pane :label="`交易 ${drawer.payments.length}`" name="payments">
            <el-table :data="drawer.payments" size="small" stripe max-height="340">
              <el-table-column class-name="font-mono" label="交易单号" min-width="150">
                <template #default="{ row }">
                  <el-tooltip :content="row.intentNo" placement="top"><span>{{ intentTail(row.intentNo) }}</span></el-tooltip>
                </template>
              </el-table-column>
              <el-table-column label="金额" width="130" align="right">
                <template #default="{ row }"><span class="num">{{ money(row.amountMinor, row.currency) }}</span></template>
              </el-table-column>
              <el-table-column label="状态" width="110">
                <template #default="{ row }">
                  <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="时间" width="150">
                <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
              </el-table-column>
              <el-table-column fixed="right" label="操作" width="70">
                <template #default="{ row }">
                  <el-button link type="primary" size="small" @click="openPayment(row)">详情</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
          <el-tab-pane :label="`退款 ${drawer.refunds.length}`" name="refunds">
            <el-table :data="drawer.refunds" size="small" stripe max-height="340">
              <el-table-column class-name="font-mono" prop="refundNo" label="退款单号" min-width="190" />
              <el-table-column class-name="font-mono" label="原交易号" min-width="150">
                <template #default="{ row }">
                  <el-tooltip :content="row.intentNo" placement="top"><span>{{ intentTail(row.intentNo) }}</span></el-tooltip>
                </template>
              </el-table-column>
              <el-table-column label="金额" width="130" align="right">
                <template #default="{ row }"><span class="num">{{ money(row.amountMinor, row.currency) }}</span></template>
              </el-table-column>
              <el-table-column label="状态" width="110">
                <template #default="{ row }">
                  <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="时间" width="150">
                <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
          <el-tab-pane :label="`拒付 ${drawer.disputes.length}`" name="disputes">
            <el-table :data="drawer.disputes" size="small" stripe max-height="340">
              <el-table-column class-name="font-mono" prop="disputeNo" label="争议号" min-width="190" />
              <el-table-column class-name="font-mono" label="交易单号" min-width="150">
                <template #default="{ row }">
                  <el-tooltip :content="row.intentNo" placement="top"><span>{{ intentTail(row.intentNo) }}</span></el-tooltip>
                </template>
              </el-table-column>
              <el-table-column prop="reasonCode" label="原因码" width="90" />
              <el-table-column label="金额" width="130" align="right">
                <template #default="{ row }"><span class="num">{{ money(row.amountMinor, row.currency) }}</span></template>
              </el-table-column>
              <el-table-column label="状态" width="110">
                <template #default="{ row }">
                  <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </div>

      <template #footer>
        <div class="dlg-footer">
          <el-button v-if="drawer.merchant" v-perm="'merchant:edit'" size="small" @click="openFee(drawer.merchant)">改费率</el-button>
          <span v-else />
          <el-button size="small" @click="drawer.open = false">关闭</el-button>
        </div>
      </template>
    </el-dialog>

    <el-dialog v-model="createDialog.open" title="新增商户（进件）" width="560px">
      <el-form label-width="110px">
        <el-form-item label="商户名称"><el-input v-model="createForm.name" placeholder="如 极光环球百货（美国）" /></el-form-item>
        <el-form-item label="注册国家">
          <el-select v-model="createForm.country" style="width: 160px">
            <el-option v-for="c in ['US', 'GB', 'DE', 'FR', 'SG', 'HK', 'JP', 'KR', 'CN', 'TH', 'MY', 'ID', 'PH', 'VN', 'AE', 'AU', 'BR', 'CA']" :key="c" :label="`${countryText(c)} ${c}`" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="结算币种">
          <el-select v-model="createForm.settlementCurrency" style="width: 160px">
            <el-option v-for="c in ['USD', 'EUR', 'GBP', 'SGD', 'HKD', 'CNY', 'JPY', 'KRW', 'THB', 'MYR', 'IDR', 'PHP', 'VND', 'AED', 'AUD', 'BRL', 'CAD']" :key="c" :label="currencyFull(c)" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="商户类别码"><el-input v-model="createForm.mcc" style="width: 140px" /></el-form-item>
        <el-form-item label="费率（bps）">
          <el-input-number v-model="createForm.feeRateBps" :min="0" :max="10000" :step="10" style="width: 160px" />
          <span class="muted" style="margin-left: 10px">250 bps = 2.50%</span>
        </el-form-item>
        <el-form-item label="固定手续费">
          <el-input-number v-model="createForm.fixedFeeAmount" :min="0" :precision="2" :step="0.1" style="width: 160px" />
          <span class="muted" style="margin-left: 10px">{{ createForm.settlementCurrency }} / 笔</span>
        </el-form-item>
        <el-form-item label="风险等级">
          <el-radio-group v-model="createForm.riskLevel">
            <el-radio-button value="LOW">低风险</el-radio-button>
            <el-radio-button value="NORMAL">普通</el-radio-button>
            <el-radio-button value="HIGH">高风险</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="createDialog.submitting" @click="submitCreate">提交进件</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="feeDialog.open" title="调整费率" width="480px">
      <el-form label-width="110px">
        <el-form-item label="商户">
          <span>{{ feeForm.name }}</span>
          <span class="muted" style="margin-left: 8px">{{ feeForm.merchantNo }}</span>
        </el-form-item>
        <el-form-item label="费率（bps）">
          <el-input-number v-model="feeForm.feeRateBps" :min="0" :max="10000" :step="10" style="width: 160px" />
          <span class="muted" style="margin-left: 10px">{{ (Number(feeForm.feeRateBps) / 100).toFixed(2) }}%</span>
        </el-form-item>
        <el-form-item label="固定手续费">
          <el-input-number v-model="feeForm.fixedFeeAmount" :min="0" :precision="2" :step="0.1" style="width: 160px" />
          <span class="muted" style="margin-left: 10px">{{ feeForm.currency }} / 笔</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="feeDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="feeDialog.submitting" @click="submitFee">保存</el-button>
      </template>
    </el-dialog>

    <PaymentDetailDialog v-model="payDialog.open" :intent-no="payDialog.intentNo" />
  </div>
</template>

<style scoped>
.drawer-body {
  padding: 4px 0;
}

.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 0 14px;
}

.drawer-title {
  font-size: 17px;
  font-weight: 700;
}

.dlg-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
</style>
