<script setup>
import { ref, reactive, onMounted, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import api from '@/api'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { amount, money, statusText, statusType, time } from '@/lib/format'

const route = useRoute()
const router = useRouter()

const tab = ref('batches')
const loading = ref(false)
const running = ref(false)

const batches = ref([])
const payables = ref([])
const statements = ref([])
const payouts = ref([])
const stmtMerchant = ref('')

const drawer = reactive({ open: false, loading: false, batch: null, items: [] })

const statementView = computed(() => {
  const kw = stmtMerchant.value.trim()
  if (!kw) return statements.value
  return statements.value.filter(s => s.merchantNo.includes(kw) || (s.merchantName || '').includes(kw))
})

const payableTotal = computed(() => payables.value.length)

const batchPager = usePager(batches)
const payablePager = usePager(payables)
const statementPager = usePager(statementView)
const payoutPager = usePager(payouts)
const { page: batchPage, size: batchSize, total: batchTotal, rows: batchRows } = batchPager
const { page: payablePage, size: payableSize, total: payableRowsTotal, rows: payableRows } = payablePager
const { page: statementPage, size: statementSize, total: statementTotal, rows: statementRows } = statementPager
const { page: payoutPage, size: payoutSize, total: payoutTotal, rows: payoutRows } = payoutPager

async function loadBatches() {
  batches.value = await api.settlements()
  batchPage.value = 1
}

async function loadPayables() {
  payables.value = await api.settlementPayables()
  payablePage.value = 1
}

async function loadStatements() {
  statements.value = await api.settlementStatements()
  statementPage.value = 1
}

async function loadPayouts() {
  payouts.value = await api.settlementPayouts()
  payoutPage.value = 1
}

async function load() {
  loading.value = true
  try {
    await Promise.all([loadBatches(), loadPayables(), loadStatements(), loadPayouts()])
  } finally {
    loading.value = false
  }
}

async function run() {
  running.value = true
  try {
    const created = await api.runSettlement()
    ElMessage.success(`生成 ${created.length} 个清算批次`)
    await load()
  } finally {
    running.value = false
  }
}

async function openBatch(batch) {
  drawer.open = true
  drawer.batch = batch
  drawer.items = []
  drawer.loading = true
  try {
    drawer.items = await api.settlementItems(batch.batchNo)
  } finally {
    drawer.loading = false
  }
}

async function doPayout(row) {
  await ElMessageBox.confirm(
    `确认向「${row.merchantName || row.merchantNo}」打款 ${money(row.payableMinor, row.currency)}？`,
    '商户出款',
    { type: 'warning', confirmButtonText: '确认打款' }
  )
  const result = await api.payout(row.merchantNo, row.currency)
  ElMessage.success(`打款完成 ${result.payoutNo}，金额 ${money(result.amountMinor, result.currency)}`)
  await load()
}

function goMerchant(merchantNo) {
  router.push({ path: '/merchants', query: { merchantNo } })
}

function openBatchByNo(batchNo) {
  const target = batches.value.find(b => b.batchNo === batchNo)
  if (target) openBatch(target)
}

async function onTabChange() {
  if (tab.value === 'payables') await loadPayables()
  else if (tab.value === 'statements') await loadStatements()
  else if (tab.value === 'payouts') await loadPayouts()
}

onMounted(async () => {
  await load()
  const batchNo = route.query.batchNo
  if (batchNo) {
    const target = batches.value.find(b => b.batchNo === String(batchNo))
    if (target) await openBatch(target)
  }
  if (route.query.tab) tab.value = String(route.query.tab)
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>清算与结算</h2>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button type="primary" :loading="running" @click="run">跑一次清算</el-button>
      </div>
    </div>

    <el-card class="table-card tabs-card" shadow="never">
      <el-tabs v-model="tab" @tab-change="onTabChange">
        <el-tab-pane :label="`清算批次（${batchTotal}）`" name="batches">
          <el-table v-loading="loading" :data="batchRows" size="small" stripe @row-click="openBatch">
            <el-table-column class-name="font-mono" prop="batchNo" label="批次号" min-width="230" />
            <el-table-column prop="channelName" label="渠道" min-width="150" />
            <el-table-column prop="settleDate" label="结算日" width="110" />
            <el-table-column label="币种" width="80">
              <template #default="{ row }">{{ row.currency }}</template>
            </el-table-column>
            <el-table-column label="交易总额" width="160" align="right">
              <template #default="{ row }"><span class="num">{{ amount(row.grossMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="渠道成本" width="140" align="right">
              <template #default="{ row }"><span class="num muted">{{ amount(row.channelCostMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="净额" width="160" align="right">
              <template #default="{ row }"><span class="num strong">{{ amount(row.netMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column align="center" prop="itemCount" label="笔数" width="80" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="生成时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <el-pagination
              v-model:current-page="batchPage"
              v-model:page-size="batchSize"
              :page-sizes="PAGE_SIZES"
              :total="batchTotal"
              background
              layout="total, sizes, prev, pager, next, jumper"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane :label="`待打款（${payableTotal}）`" name="payables">
          <el-table v-loading="loading" :data="payableRows" size="small" stripe>
            <el-table-column label="商户" min-width="200">
              <template #default="{ row }">
                <el-button link type="primary" @click="goMerchant(row.merchantNo)">{{ row.merchantName || row.merchantNo }}</el-button>
                <div class="muted">{{ row.merchantNo }}</div>
              </template>
            </el-table-column>
            <el-table-column prop="currency" label="币种" width="80" />
            <el-table-column label="可结算金额" width="170" align="right">
              <template #default="{ row }"><span class="num strong">{{ money(row.payableMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="账户" min-width="230">
              <template #default="{ row }"><span class="muted">{{ row.accountNo }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="110">
              <template #default="{ row }">
                <el-button type="primary" link size="small" @click="doPayout(row)">打款</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <el-pagination
              v-model:current-page="payablePage"
              v-model:page-size="payableSize"
              :page-sizes="PAGE_SIZES"
              :total="payableRowsTotal"
              background
              layout="total, sizes, prev, pager, next, jumper"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane :label="`结算单（${statementTotal}）`" name="statements">
          <div class="pane-toolbar">
            <el-input v-model="stmtMerchant" clearable placeholder="商户号或名称" style="width: 240px" />
          </div>
          <el-table v-loading="loading" :data="statementRows" size="small" stripe>
            <el-table-column class-name="font-mono" prop="batchNo" label="批次号" min-width="220" />
            <el-table-column prop="settleDate" label="结算日" width="110" />
            <el-table-column label="商户" min-width="190">
              <template #default="{ row }">
                <el-button link type="primary" @click="goMerchant(row.merchantNo)">{{ row.merchantName || row.merchantNo }}</el-button>
              </template>
            </el-table-column>
            <el-table-column prop="channelCode" label="渠道" width="130" />
            <el-table-column prop="currency" label="币种" width="80" />
            <el-table-column label="交易总额" width="150" align="right">
              <template #default="{ row }"><span class="num">{{ amount(row.grossMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="渠道成本" width="140" align="right">
              <template #default="{ row }"><span class="num muted">{{ amount(row.channelCostMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="商户净收" width="150" align="right">
              <template #default="{ row }"><span class="num strong">{{ amount(row.netMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column align="center" prop="itemCount" label="笔数" width="80" />
            <el-table-column label="操作" width="90">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openBatchByNo(row.batchNo)">明细</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <el-pagination
              v-model:current-page="statementPage"
              v-model:page-size="statementSize"
              :page-sizes="PAGE_SIZES"
              :total="statementTotal"
              background
              layout="total, sizes, prev, pager, next, jumper"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane :label="`打款记录（${payoutTotal}）`" name="payouts">
          <el-table v-loading="loading" :data="payoutRows" size="small" stripe>
            <el-table-column class-name="font-mono" prop="payoutNo" label="打款单号" min-width="190" />
            <el-table-column label="商户" min-width="180">
              <template #default="{ row }">
                <el-button link type="primary" @click="goMerchant(row.merchantNo)">{{ row.merchantNo }}</el-button>
              </template>
            </el-table-column>
            <el-table-column prop="currency" label="币种" width="80" />
            <el-table-column label="打款金额" width="170" align="right">
              <template #default="{ row }"><span class="num strong">{{ money(row.amountMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="打款时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <el-pagination
              v-model:current-page="payoutPage"
              v-model:page-size="payoutSize"
              :page-sizes="PAGE_SIZES"
              :total="payoutTotal"
              background
              layout="total, sizes, prev, pager, next, jumper"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="drawer.open" title="清算批次详情" width="860px" top="8vh" destroy-on-close>
      <div v-if="drawer.batch" class="drawer-body">
        <div class="drawer-head">
          <div>
            <div class="drawer-title">{{ drawer.batch.batchNo }}</div>
            <div class="muted">{{ drawer.batch.channelName }} · {{ drawer.batch.settleDate }} · {{ drawer.batch.currency }}</div>
          </div>
          <el-tag :type="statusType(drawer.batch.status)" effect="dark">{{ statusText(drawer.batch.status) }}</el-tag>
        </div>

        <div class="summary">
          <div>
            <div class="lbl">交易总额</div>
            <div class="val">{{ amount(drawer.batch.grossMinor, drawer.batch.currency) }}</div>
          </div>
          <div>
            <div class="lbl">渠道成本</div>
            <div class="val">{{ amount(drawer.batch.channelCostMinor, drawer.batch.currency) }}</div>
          </div>
          <div>
            <div class="lbl">打款净额</div>
            <div class="val accent">{{ amount(drawer.batch.netMinor, drawer.batch.currency) }}</div>
          </div>
        </div>

        <el-skeleton v-if="drawer.loading" :rows="5" animated />
        <el-table v-else :data="drawer.items" size="small">
          <el-table-column prop="intentNo" label="支付单号" min-width="190" />
          <el-table-column prop="attemptNo" label="通道尝试号" min-width="190" />
          <el-table-column label="交易额" width="140" align="right">
            <template #default="{ row }">
              <span class="num">{{ amount(row.grossMinor, drawer.batch.currency) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="渠道成本" width="120" align="right">
            <template #default="{ row }">
              <span class="num muted">{{ amount(row.channelCostMinor, drawer.batch.currency) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="净额" width="130" align="right">
            <template #default="{ row }">
              <span class="num strong">{{ amount(row.netMinor, drawer.batch.currency) }}</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.drawer-body {
  padding: 4px 24px 32px;
}

.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 0 14px;
}

.drawer-title {
  font-family: 'SF Mono', Consolas, monospace;
  font-size: 17px;
  font-weight: 700;
}

.summary {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  margin-bottom: 16px;
  padding: 14px 16px;
  background: #fbfcfe;
  border: 1px solid var(--line);
  border-radius: 8px;
}

.lbl {
  font-size: 12px;
  color: var(--muted);
}

.val {
  font-family: 'SF Mono', Consolas, monospace;
  font-weight: 600;
  margin-top: 4px;
}

.accent {
  color: var(--brand);
}

.strong {
  font-weight: 700;
}
</style>
