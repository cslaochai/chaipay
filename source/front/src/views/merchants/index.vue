<script setup>
import { onMounted, reactive, ref, computed } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import merchantApi from '@/api/merchant'
import api from '@/api'
import refundApi from '@/api/refund'
import PaymentDetailDialog from '@/components/PaymentDetailDialog.vue'
import { PAGE_SIZES } from '@/lib/pagination'
import { hasPerm } from '@/lib/auth'
import {
  money, statusText, statusType, time, decimals, riskText, riskType, mccText,
  countryText, currencyFull, percent
} from '@/lib/format'

const route = useRoute()
const loading = ref(false)
const list = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(20)
const keyword = ref('')
const tab = ref('payments')

/** 注册地固定字典：商户上万条后不能再从列表里推国家，否则第一页只能看到一个国家 */
const COUNTRY_CODES = ['AE', 'AT', 'AU', 'BE', 'BR', 'CA', 'CH', 'CN', 'DE', 'DK', 'ES', 'FI', 'FR', 'GB', 'GR', 'HK', 'ID', 'IE', 'IN', 'IT', 'JP', 'KR', 'MX', 'MY', 'NL', 'NO', 'PH', 'PL', 'PT', 'SA', 'SE', 'SG', 'TH', 'TR', 'TW', 'US', 'VN', 'ZA']
const countryOptions = COUNTRY_CODES.map(c => ({ value: c, label: `${countryText(c)} ${c}` }))
const statusOptions = [
  { value: 'ACTIVE', label: '启用' },
  { value: 'SUSPENDED', label: '已停用' },
  { value: 'CLOSED', label: '已关闭' }
]

const filter = reactive({ country: '', status: '' })

/** 操作列「更多」里的费率/启停按钮，按权限显示 */
const canEditMerchant = computed(() => hasPerm('merchant:edit'))

function query() {
  return {
    keyword: keyword.value.trim() || undefined,
    country: filter.country || undefined,
    status: filter.status || undefined,
    pageNum: pageNum.value,
    pageSize: pageSize.value
  }
}

async function load() {
  loading.value = true
  try {
    const data = await merchantApi.page(query())
    list.value = data.list || []
    total.value = Number(data.total || 0)
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

function reset() {
  keyword.value = ''
  filter.country = ''
  filter.status = ''
  search()
}

function onSizeChange(size) {
  pageSize.value = size
  pageNum.value = 1
  load()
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

/** 费率申请：只提交申请，审核通过后才写回商户 */
const feeDialog = reactive({ open: false, submitting: false, reason: '' })
const feeForm = reactive({
  merchantNo: '', name: '', currency: 'USD',
  currentRateBps: 0, currentFixedMinor: 0,
  feeRateBps: 0, fixedFeeAmount: 0
})

const drawer = reactive({ open: false, loading: false, merchant: null, payments: [], refunds: [], disputes: [], account: null })
const drawerRatePage = reactive({ list: [], total: 0, pageNum: 1, pageSize: 10, loading: false })
const payDialog = reactive({ open: false, intentNo: '' })

/** 详情页签里的汇总：金额按结算币种累计，最近交易取列表第一笔 */
const detailPaySum = computed(() => drawer.payments.reduce((s, p) => s + Number(p.amountMinor || 0), 0))
const detailLastTrade = computed(() => (drawer.payments[0] ? time(drawer.payments[0].createdAt) : '-'))

/** 费率审核工作台 */
const review = reactive({
  open: false, loading: false, status: 'PENDING', list: [], total: 0, pageNum: 1, pageSize: 10
})
const pendingCount = ref(0)

async function loadPendingCount() {
  try {
    pendingCount.value = Number(await merchantApi.pendingRateChangeCount()) || 0
  } catch {
    pendingCount.value = 0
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
    const created = await merchantApi.create({
      name: createForm.name,
      country: createForm.country,
      settlementCurrency: createForm.settlementCurrency,
      mcc: createForm.mcc,
      feeRateBps: Number(createForm.feeRateBps),
      fixedFeeMinor: fixedMinor,
      riskLevel: createForm.riskLevel
    })
    ElMessage.success(`进件成功，商户号 ${created?.merchantNo || ''}`)
    createDialog.open = false
    pageNum.value = 1
    await load()
  } finally {
    createDialog.submitting = false
  }
}

function openFee(row) {
  feeForm.merchantNo = row.merchantNo
  feeForm.name = row.name
  feeForm.currency = row.settlementCurrency || 'USD'
  feeForm.currentRateBps = row.feeRateBps
  feeForm.currentFixedMinor = row.fixedFeeMinor
  feeForm.feeRateBps = row.feeRateBps
  feeForm.fixedFeeAmount = Number(row.fixedFeeMinor || 0) / Math.pow(10, decimals(row.settlementCurrency))
  feeDialog.reason = ''
  feeDialog.open = true
}

async function submitFee() {
  const reason = feeDialog.reason.trim()
  if (!reason) {
    ElMessage.warning('请填写调整原因，审核时要看')
    return
  }
  const fixedMinor = Math.round(Number(feeForm.fixedFeeAmount || 0) * Math.pow(10, decimals(feeForm.currency)))
  if (Number(feeForm.feeRateBps) === feeForm.currentRateBps && fixedMinor === feeForm.currentFixedMinor) {
    ElMessage.warning('新费率与当前一致，无需提交')
    return
  }
  feeDialog.submitting = true
  try {
    await merchantApi.submitRateChange(feeForm.merchantNo, {
      feeRateBps: Number(feeForm.feeRateBps),
      fixedFeeMinor: fixedMinor,
      reason
    })
    ElMessage.success('已提交，待风控审核通过后生效')
    feeDialog.open = false
    await Promise.all([load(), loadPendingCount()])
    if (drawer.open && drawer.merchant) {
      await Promise.all([refreshMerchant(), loadDrawerRates()])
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

async function refreshMerchant() {
  drawer.merchant = await merchantApi.detail(drawer.merchant.merchantNo)
}

/** 详情在弹框里看，交易/退款/费率都在页签里切，不再跳路由 */
async function openDetail(row, initialTab = 'payments', page = 1) {
  tab.value = initialTab
  drawer.open = true
  drawer.loading = true
  drawer.merchant = null
  drawer.payments = []
  drawer.refunds = []
  drawer.disputes = []
  drawer.account = null
  drawerRatePage.list = []
  drawerRatePage.total = 0
  drawerRatePage.pageNum = page
  try {
    const [m, payments, refunds, disputes, account] = await Promise.all([
      merchantApi.detail(row.merchantNo),
      api.payments({ merchantNo: row.merchantNo, limit: 50 }),
      refundApi.list({ merchantNo: row.merchantNo, limit: 50 }),
      api.disputes(),
      merchantApi.accountSummary(row.merchantNo).catch(() => null)
    ])
    drawer.merchant = m
    drawer.payments = payments || []
    drawer.refunds = refunds || []
    drawer.disputes = (disputes || []).filter(d => d.merchantNo === row.merchantNo)
    drawer.account = account
    await loadDrawerRates(page)
  } finally {
    drawer.loading = false
  }
}

/** 审核商户提交的结算卡：通过后同币种旧卡自动停用 */
async function reviewCard(row, approve) {
  let note = approve ? '审核通过' : ''
  if (!approve) {
    const input = await ElMessageBox.prompt('填写驳回原因，商户登录后能看到', '驳回结算卡', {
      inputPlaceholder: '如：户名与营业执照不一致'
    }).catch(() => null)
    if (!input) return
    note = input.value
  }
  await merchantApi.reviewSettleCard(drawer.merchant.merchantNo, row.id, approve, note)
  ElMessage.success(approve ? '已通过，旧卡同时停用' : '已驳回')
  drawer.account = await merchantApi.accountSummary(drawer.merchant.merchantNo)
}

async function loadDrawerRates(page = drawerRatePage.pageNum) {
  if (!drawer.merchant) return
  drawerRatePage.loading = true
  drawerRatePage.pageNum = page
  try {
    const data = await merchantApi.merchantRateChanges(drawer.merchant.merchantNo, {
      pageNum: page, pageSize: drawerRatePage.pageSize
    })
    drawerRatePage.list = data.list || []
    drawerRatePage.total = Number(data.total || 0)
  } finally {
    drawerRatePage.loading = false
  }
}

function openPayment(row) {
  payDialog.intentNo = row.intentNo
  payDialog.open = true
}

function openReview() {
  review.status = 'PENDING'
  review.pageNum = 1
  review.open = true
  loadReview()
}

async function loadReview() {
  review.loading = true
  try {
    const data = await merchantApi.rateChanges({
      status: review.status || undefined,
      pageNum: review.pageNum,
      pageSize: review.pageSize
    })
    review.list = data.list || []
    review.total = Number(data.total || 0)
  } finally {
    review.loading = false
  }
}

function reviewSizeChange(size) {
  review.pageSize = size
  review.pageNum = 1
  loadReview()
}

async function approve(row) {
  const { value } = await ElMessageBox.prompt(
    `通过后「${row.merchantName}」费率立即切到 ${percent(row.afterRateBps / 10000)}，审核意见可空`,
    '审核通过', { confirmButtonText: '通过', cancelButtonText: '取消', inputPlaceholder: '审核意见（可空）', inputValue: '' }
  )
  await merchantApi.approveRateChange(row.changeNo, { remark: value || '' })
  ElMessage.success('已通过，新费率立即生效')
  await afterReview()
}

async function reject(row) {
  const { value } = await ElMessageBox.prompt(
    `驳回后「${row.merchantName}」保持原费率 ${percent(row.beforeRateBps / 10000)}，请填写驳回原因`,
    '驳回申请', {
      confirmButtonText: '驳回', cancelButtonText: '取消', type: 'warning',
      inputPlaceholder: '驳回原因', inputValidator: v => (v && v.trim() ? true : '驳回原因必填')
    }
  )
  await merchantApi.rejectRateChange(row.changeNo, { remark: value.trim() })
  ElMessage.success('已驳回')
  await afterReview()
}

async function afterReview() {
  await Promise.all([loadReview(), loadPendingCount(), load()])
  if (drawer.open && drawer.merchant) {
    await Promise.all([refreshMerchant(), loadDrawerRates()])
  }
}

onMounted(async () => {
  if (route.query.merchantNo) {
    keyword.value = String(route.query.merchantNo)
  }
  await Promise.all([load(), loadPendingCount()])
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>商户管理</h2>
        <p class="sub">已开户商户的档案、费率与状态；新商户资料先走「进件管理」提交申请，审核通过才在这里开户。</p>
      </div>
      <div class="toolbar">
        <el-badge :value="pendingCount" :hidden="!pendingCount" :max="99">
          <el-button v-perm="'merchant:rate:approve'" @click="openReview">费率审核</el-button>
        </el-badge>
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
            <el-select v-model="filter.country" clearable filterable placeholder="全部" style="width: 150px">
              <el-option v-for="c in countryOptions" :key="c.value" :label="c.label" :value="c.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="filter.status" clearable placeholder="全部" style="width: 130px">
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
      <el-table v-loading="loading" :data="list" size="small" stripe class="merchant-table">
        <el-table-column class-name="font-mono" prop="merchantNo" label="商户号" width="116" />
        <el-table-column prop="name" label="商户名称" min-width="240" show-overflow-tooltip />
        <el-table-column label="注册地 / 行业" width="150" show-overflow-tooltip>
          <template #default="{ row }">
            {{ countryText(row.country) }}<span class="muted"> · {{ mccText(row.mcc) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结算币种" width="76">
          <template #default="{ row }"><span class="nowrap" :title="currencyFull(row.settlementCurrency)">{{ row.settlementCurrency }}</span></template>
        </el-table-column>
        <el-table-column label="手续费率" width="160" align="right">
          <template #default="{ row }">
            <span class="nowrap" :title="`${row.feeRateBps} bps`">
              <span class="num">{{ percent(row.feeRateBps / 10000) }}</span>
              <span class="muted"> + {{ money(row.fixedFeeMinor, row.settlementCurrency) }}/笔</span>
            </span>
          </template>
        </el-table-column>
        <el-table-column label="风险" width="68">
          <template #default="{ row }">
            <el-tag size="small" :type="riskType(row.riskLevel)" effect="plain">{{ riskText(row.riskLevel) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="72">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="112">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click.stop="openDetail(row)">详情</el-button>
            <el-dropdown trigger="click" @click.stop>
              <el-button link type="primary" size="small">更多</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item @click="openDetail(row, 'payments')">交易明细</el-dropdown-item>
                  <el-dropdown-item @click="openDetail(row, 'refunds')">退款记录</el-dropdown-item>
                  <el-dropdown-item v-if="canEditMerchant" divided @click="openFee(row)">调整费率</el-dropdown-item>
                  <el-dropdown-item v-if="canEditMerchant" @click="toggleStatus(row)">
                    {{ row.status === 'ACTIVE' ? '停用商户' : '启用商户' }}
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-table-column>
      </el-table>
      <div class="list-footer">
        <el-pagination
          v-model:current-page="pageNum"
          :page-size="pageSize"
          :page-sizes="PAGE_SIZES"
          :total="total"
          background
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="load"
          @size-change="onSizeChange"
        />
      </div>
    </el-card>

    <el-dialog v-model="drawer.open" title="商户详情" width="900px" top="6vh" destroy-on-close>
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
            <dt>注册国家</dt><dd>{{ countryText(drawer.merchant.country) }}（{{ drawer.merchant.country }}）</dd>
            <dt>行业类别</dt><dd>{{ mccText(drawer.merchant.mcc) }}<span class="muted"> {{ drawer.merchant.mcc || '' }}</span></dd>
            <dt>结算币种</dt><dd>{{ currencyFull(drawer.merchant.settlementCurrency) }}</dd>
            <dt>手续费率</dt><dd>{{ percent(drawer.merchant.feeRateBps / 10000) }} + {{ money(drawer.merchant.fixedFeeMinor, drawer.merchant.settlementCurrency) }}/笔<span class="muted">（{{ drawer.merchant.feeRateBps }} bps）</span></dd>
            <dt>风险等级</dt><dd>{{ riskText(drawer.merchant.riskLevel) }}</dd>
            <dt>进件时间</dt><dd>{{ time(drawer.merchant.createdAt) }}</dd>
            <dt>近 50 笔合计</dt><dd>{{ money(detailPaySum, drawer.merchant.settlementCurrency) }}</dd>
            <dt>最近交易</dt><dd>{{ detailLastTrade }}</dd>
            <dt>拒付记录</dt><dd>{{ drawer.disputes.length }} 笔</dd>
          </div>
        </div>

        <el-tabs v-model="tab" style="margin-top: 12px">
          <el-tab-pane :label="`交易 ${drawer.payments.length}`" name="payments">
            <el-table :data="drawer.payments" size="small" stripe max-height="340">
              <el-table-column class-name="font-mono" label="交易单号" min-width="200">
                <template #default="{ row }">{{ row.intentNo }}</template>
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
              <el-table-column class-name="font-mono" label="原交易号" min-width="200">
                <template #default="{ row }">{{ row.intentNo }}</template>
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
              <el-table-column class-name="font-mono" label="交易单号" min-width="200">
                <template #default="{ row }">{{ row.intentNo }}</template>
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
          <el-tab-pane label="账户与结算卡" name="account">
            <template v-if="drawer.account">
              <div class="acct-strip">
                <div class="acct-item">
                  <span>待结算</span>
                  <b>{{ money(drawer.account.pendingSettleMinor, drawer.account.currency) }}</b>
                </div>
                <div class="acct-item">
                  <span>累计已打款</span>
                  <b>{{ money(drawer.account.paidOutMinor, drawer.account.currency) }}</b>
                </div>
                <div class="acct-item">
                  <span>子账号</span>
                  <b>{{ drawer.account.userCount }}</b>
                </div>
                <div class="acct-item">
                  <span>应用号</span>
                  <b class="mono small">{{ drawer.account.appId || '-' }}</b>
                </div>
              </div>
              <el-table :data="drawer.account.settleCards" size="small" stripe max-height="300" class="settle-table">
                <el-table-column prop="bankName" label="开户银行" width="160" show-overflow-tooltip />
                <el-table-column prop="accountName" label="户名" width="150" show-overflow-tooltip />
                <el-table-column prop="accountNoMasked" label="卡号" width="158" class-name="font-mono" />
                <el-table-column prop="currency" label="币种" width="56" />
                <el-table-column label="状态" width="84">
                  <template #default="{ row }">
                    <el-tag
                      size="small"
                      :title="row.reviewNote || ''"
                      :type="row.status === 'ACTIVE' ? 'success' : row.status === 'PENDING' ? 'warning' : 'info'"
                    >
                      {{ row.status === 'ACTIVE' ? '已生效' : row.status === 'PENDING' ? '待审核' : row.status === 'REJECTED' ? '已驳回' : '已停用' }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="提交" width="160">
                  <template #default="{ row }"><span class="muted nowrap">{{ time(row.createdAt) }}</span></template>
                </el-table-column>
                <el-table-column v-if="canEditMerchant" label="操作" width="80" fixed="right">
                  <template #default="{ row }">
                    <template v-if="row.status === 'PENDING'">
                      <el-button link type="primary" size="small" @click="reviewCard(row, true)">通过</el-button>
                      <el-button link type="danger" size="small" @click="reviewCard(row, false)">驳回</el-button>
                    </template>
                    <span v-else class="muted">—</span>
                  </template>
                </el-table-column>
              </el-table>
            </template>
            <div v-else class="muted" style="padding: 18px">账户数据加载失败，可能是该商户没有结算账户。</div>
          </el-tab-pane>
          <el-tab-pane :label="`费率变更 ${drawerRatePage.total}`" name="rates">
            <el-table v-loading="drawerRatePage.loading" :data="drawerRatePage.list" size="small" stripe max-height="300">
              <el-table-column class-name="font-mono" prop="changeNo" label="变更单号" min-width="170" />
              <el-table-column label="费率" width="180" align="right">
                <template #default="{ row }">
                  <span class="muted">{{ percent(row.beforeRateBps / 10000) }}</span>
                  <span> → </span>
                  <span class="num">{{ percent(row.afterRateBps / 10000) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="固定费" width="150" align="right">
                <template #default="{ row }">
                  <span class="muted">{{ money(row.beforeFixedFeeMinor, row.currency) }}</span> →
                  <span class="num">{{ money(row.afterFixedFeeMinor, row.currency) }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="reason" label="原因" min-width="150" show-overflow-tooltip />
              <el-table-column label="状态" width="90">
                <template #default="{ row }">
                  <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="申请" width="150">
                <template #default="{ row }">
                  <span>{{ row.requestedBy }}</span>
                  <div class="muted">{{ time(row.requestedAt) }}</div>
                </template>
              </el-table-column>
              <el-table-column label="审核" width="150">
                <template #default="{ row }">
                  <span v-if="row.reviewedBy">{{ row.reviewedBy }}</span>
                  <span v-else class="muted">-</span>
                  <div class="muted">{{ row.reviewedAt ? time(row.reviewedAt) : '' }}</div>
                </template>
              </el-table-column>
            </el-table>
            <div class="list-footer" v-if="drawerRatePage.total > drawerRatePage.pageSize">
              <el-pagination
                v-model:current-page="drawerRatePage.pageNum"
                :page-size="drawerRatePage.pageSize"
                :total="drawerRatePage.total"
                small
                background
                layout="prev, pager, next"
                @current-change="loadDrawerRates"
              />
            </div>
          </el-tab-pane>
        </el-tabs>
      </div>

      <template #footer>
        <div class="dlg-footer">
          <el-button v-if="drawer.merchant" v-perm="'merchant:edit'" size="small" @click="openFee(drawer.merchant)">申请调费率</el-button>
          <span v-else />
          <el-button size="small" @click="drawer.open = false">关闭</el-button>
        </div>
      </template>
    </el-dialog>

    <el-dialog v-model="createDialog.open" title="新增商户（进件）" width="560px">
      <el-form label-width="110px">
        <el-form-item label="商户名称"><el-input v-model="createForm.name" placeholder="如 极光环球百货（美国）" /></el-form-item>
        <el-form-item label="注册国家">
          <el-select v-model="createForm.country" filterable style="width: 200px">
            <el-option v-for="c in countryOptions" :key="c.value" :label="c.label" :value="c.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="结算币种">
          <el-select v-model="createForm.settlementCurrency" filterable style="width: 200px">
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
        <el-form-item label="商户号">
          <span class="muted">系统按「MER + 注册国 + 4 位顺序号」自动生成，如 MERUS0001</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="createDialog.submitting" @click="submitCreate">提交进件</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="feeDialog.open" title="申请调整费率" width="520px">
      <el-alert type="info" :closable="false" show-icon style="margin-bottom: 14px"
        title="提交后不立即生效，需风控审核通过；审核通过前仅保留一条待审申请。" />
      <el-form label-width="110px">
        <el-form-item label="商户">
          <span>{{ feeForm.name }}</span>
          <span class="muted" style="margin-left: 8px">{{ feeForm.merchantNo }}</span>
        </el-form-item>
        <el-form-item label="当前费率">
          <span class="muted">
            {{ percent(feeForm.currentRateBps / 10000) }} + {{ money(feeForm.currentFixedMinor, feeForm.currency) }}/笔
          </span>
        </el-form-item>
        <el-form-item label="调整后费率">
          <el-input-number v-model="feeForm.feeRateBps" :min="0" :max="10000" :step="10" style="width: 150px" />
          <span class="muted" style="margin-left: 10px">{{ (Number(feeForm.feeRateBps) / 100).toFixed(2) }}%</span>
        </el-form-item>
        <el-form-item label="固定手续费">
          <el-input-number v-model="feeForm.fixedFeeAmount" :min="0" :precision="2" :step="0.1" style="width: 150px" />
          <span class="muted" style="margin-left: 10px">{{ feeForm.currency }} / 笔</span>
        </el-form-item>
        <el-form-item label="调整原因">
          <el-input v-model="feeDialog.reason" type="textarea" :rows="3" maxlength="200" show-word-limit
            placeholder="如：商户月交易额达标，按协议下调 10bps" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="feeDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="feeDialog.submitting" @click="submitFee">提交审核</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="review.open" title="费率变更审核" size="860px" destroy-on-close>
      <div class="review-bar">
        <el-radio-group v-model="review.status" size="small" @change="review.pageNum = 1; loadReview()">
          <el-radio-button value="PENDING">待审核</el-radio-button>
          <el-radio-button value="APPROVED">已通过</el-radio-button>
          <el-radio-button value="REJECTED">已驳回</el-radio-button>
          <el-radio-button value="">全部</el-radio-button>
        </el-radio-group>
        <span class="muted">共 {{ review.total }} 条</span>
      </div>
      <el-table v-loading="review.loading" :data="review.list" size="small" stripe>
        <el-table-column class-name="font-mono" prop="changeNo" label="变更单号" width="170" />
        <el-table-column label="商户" min-width="200">
          <template #default="{ row }">
            {{ row.merchantName }}
            <div class="muted font-mono">{{ row.merchantNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="费率" width="170" align="right">
          <template #default="{ row }">
            <span class="muted">{{ percent(row.beforeRateBps / 10000) }}</span>
            <span> → </span>
            <span class="num">{{ percent(row.afterRateBps / 10000) }}</span>
            <div class="muted">
              {{ money(row.beforeFixedFeeMinor, row.currency) }} → {{ money(row.afterFixedFeeMinor, row.currency) }}
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="原因" min-width="160" show-overflow-tooltip />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="申请 / 审核" width="180">
          <template #default="{ row }">
            <div>{{ row.requestedBy }}<span class="muted"> {{ time(row.requestedAt) }}</span></div>
            <div v-if="row.reviewedBy" class="muted">{{ row.reviewedBy }} {{ time(row.reviewedAt) }}</div>
            <div v-if="row.reviewRemark" class="muted ellipsis" :title="row.reviewRemark">{{ row.reviewRemark }}</div>
          </template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="110">
          <template #default="{ row }">
            <template v-if="row.status === 'PENDING'">
              <el-button v-perm="'merchant:rate:approve'" link type="success" size="small" @click="approve(row)">通过</el-button>
              <el-button v-perm="'merchant:rate:approve'" link type="danger" size="small" @click="reject(row)">驳回</el-button>
            </template>
            <span v-else class="muted">已处理</span>
          </template>
        </el-table-column>
      </el-table>
      <div class="list-footer">
        <el-pagination
          v-model:current-page="review.pageNum"
          :page-size="review.pageSize"
          :total="review.total"
          background
          layout="total, prev, pager, next"
          @current-change="loadReview"
        />
      </div>
    </el-drawer>

    <PaymentDetailDialog v-model="payDialog.open" :intent-no="payDialog.intentNo" />
  </div>
</template>

<style scoped>
/* 单号列不省略：内容长了就换行，保证完整可读 */
:deep(.el-table .cell) {
  white-space: normal;
  word-break: break-all;
}

/* 列表页一屏看更多户，单元格单行 + tooltip，不换行撑高行 */
.merchant-table :deep(.cell) {
  white-space: nowrap;
  word-break: normal;
}

.settle-table :deep(.cell) {
  white-space: nowrap;
  word-break: normal;
}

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

.review-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.ellipsis {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.nowrap {
  white-space: nowrap;
}
.acct-strip {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
  margin-bottom: 12px;
}

.acct-item {
  border: 1px solid var(--line);
  border-radius: 8px;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.acct-item span {
  font-size: 12px;
  color: var(--muted);
}

.acct-item b {
  font-size: 17px;
  font-variant-numeric: tabular-nums;
}

.acct-item b.small {
  font-size: 12.5px;
  font-weight: 500;
  word-break: break-all;
}

</style>