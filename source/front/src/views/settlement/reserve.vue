<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import reserveApi from '@/api/reserve'
import approvalApi from '@/api/approval'
import { amount, decimals, money, statusText, statusType, holdTypeText, time } from '@/lib/format'

const CURRENCIES = ['USD', 'EUR', 'GBP', 'HKD', 'CNY', 'JPY', 'SGD']
const HOLD_TYPES = [
  { value: 'MANUAL', label: '人工留存' },
  { value: 'RISK', label: '风控冻结' },
  { value: 'DISPUTE', label: '拒付冻结' }
]

const tab = ref('holds')
const loading = ref(false)
const releaseLoading = ref(false)
const route = useRoute()
const summary = ref([])
const holds = ref([])
const releases = ref([])
const applying = ref({})
const filter = reactive({ merchantNo: '', status: '' })

const holdState = reactive({ page: 1, size: 20, total: 0 })
const relState = reactive({ page: 1, size: 20, total: 0 })

const holdingText = computed(() => {
  const text = summary.value
    .filter(s => s.holdingCount > 0)
    .map(s => money(s.holdingMinor, s.currency))
    .join(' · ')
  return text || '0.00'
})

const holdingCount = computed(() => summary.value.reduce((sum, s) => sum + s.holdingCount, 0))
const releasedCount = computed(() => summary.value.reduce((sum, s) => sum + s.releasedCount, 0))

/* ---------------- 列表 ---------------- */

async function loadSummary() {
  summary.value = await reserveApi.summary()
}

async function loadHolds() {
  loading.value = true
  try {
    const params = { pageNum: holdState.page, pageSize: holdState.size }
    if (filter.merchantNo) params.merchantNo = filter.merchantNo.trim()
    if (filter.status) params.status = filter.status
    const res = await reserveApi.holdsPage(params)
    holds.value = res.list || []
    holdState.total = Number(res.total || 0)
    await Promise.all([loadSummary(), loadApplying()])
  } finally {
    loading.value = false
  }
}

/** 哪些暂扣已经有待审批的释放工单，按钮改成「审批中」 */
async function loadApplying() {
  try {
    const tickets = await approvalApi.list({ status: 'WAIT_APPROVAL', bizType: 'RESERVE_RELEASE' })
    const map = {}
    for (const t of tickets) map[t.bizNo] = t
    applying.value = map
  } catch {
    applying.value = {}
  }
}

async function loadReleases() {
  releaseLoading.value = true
  try {
    const res = await reserveApi.releasesPage({ pageNum: relState.page, pageSize: relState.size })
    releases.value = res.list || []
    relState.total = Number(res.total || 0)
    await loadSummary()
  } finally {
    releaseLoading.value = false
  }
}

function search() {
  holdState.page = 1
  loadHolds()
}

function changeHoldPage(p) {
  holdState.page = p
  loadHolds()
}

function changeHoldSize(s) {
  holdState.size = s
  holdState.page = 1
  loadHolds()
}

function changeReleasePage(p) {
  relState.page = p
  loadReleases()
}

function changeReleaseSize(s) {
  relState.size = s
  relState.page = 1
  loadReleases()
}

function reset() {
  filter.merchantNo = ''
  filter.status = ''
  search()
}

function onTabChange(name) {
  if (name === 'releases') loadReleases()
  else loadHolds()
}

/* ---------------- 手工暂扣 ---------------- */

const accrueOpen = ref(false)
const accrueSaving = ref(false)
const accrueForm = reactive({ merchantNo: '', currency: 'USD', amountYuan: 100, holdType: 'MANUAL', reason: '' })

function openAccrue() {
  accrueForm.merchantNo = filter.merchantNo || ''
  accrueForm.currency = 'USD'
  accrueForm.amountYuan = 100
  accrueForm.holdType = 'MANUAL'
  accrueForm.reason = ''
  accrueOpen.value = true
}

async function submitAccrue() {
  if (!accrueForm.merchantNo) return ElMessage.warning('请填写商户号')
  if (!(Number(accrueForm.amountYuan) > 0)) return ElMessage.warning('暂扣金额必须大于 0')
  accrueSaving.value = true
  try {
    const minor = Math.round(Number(accrueForm.amountYuan) * Math.pow(10, decimals(accrueForm.currency)))
    await reserveApi.accrue({
      merchantNo: accrueForm.merchantNo.trim(),
      currency: accrueForm.currency,
      amountMinor: minor,
      holdType: accrueForm.holdType,
      reason: accrueForm.reason || undefined
    })
    ElMessage.success('已暂扣，商户可打款余额同步减少')
    accrueOpen.value = false
    await loadHolds()
  } finally {
    accrueSaving.value = false
  }
}

/* ---------------- 留存策略 ---------------- */

const policyOpen = ref(false)
const policySaving = ref(false)
const policyForm = reactive({ merchantNo: '', ratePercent: 5, holdDays: 90 })

function openPolicy() {
  policyForm.merchantNo = filter.merchantNo || ''
  policyForm.ratePercent = 5
  policyForm.holdDays = 90
  policyOpen.value = true
}

async function submitPolicy() {
  if (!policyForm.merchantNo) return ElMessage.warning('请填写商户号')
  policySaving.value = true
  try {
    await reserveApi.setPolicy(policyForm.merchantNo.trim(), {
      rateBps: Math.round(Number(policyForm.ratePercent) * 100),
      holdDays: Number(policyForm.holdDays)
    })
    ElMessage.success('留存策略已保存，下个结算批次生效')
    policyOpen.value = false
  } finally {
    policySaving.value = false
  }
}

/* ---------------- 批次计提 / 释放 ---------------- */

const batchOpen = ref(false)
const batchSaving = ref(false)
const batchNo = ref('')

function openBatch() {
  batchNo.value = ''
  batchOpen.value = true
}

async function submitBatch() {
  if (!batchNo.value) return ElMessage.warning('请填写结算批次号')
  batchSaving.value = true
  try {
    const created = await reserveApi.accrueBatch(batchNo.value.trim())
    ElMessage.success(`已计提 ${created.length} 笔保证金`)
    batchOpen.value = false
    await loadHolds()
  } finally {
    batchSaving.value = false
  }
}

async function releaseRow(row) {
  const { value } = await ElMessageBox.prompt(
    `申请释放 ${row.holdNo} 的 ${money(row.amountMinor, row.currency)}，提交后由风控审批，通过才退回商户待结算。`,
    '申请释放保证金',
    {
      confirmButtonText: '提交申请',
      cancelButtonText: '取消',
      inputPlaceholder: '申请原因，如 观察期已满、拒付已结案',
      inputValidator: v => (v && v.trim() ? true : '申请原因必填')
    }
  )
  await reserveApi.applyRelease(row.holdNo, value.trim())
  ElMessage.success('已提交审批，等待风控放行')
  await loadHolds()
}

async function releaseDue() {
  await ElMessageBox.confirm(
    '只释放观察期已到的滚动保证金，风控与拒付冻结不会动。',
    '到期释放',
    { type: 'warning', confirmButtonText: '执行', cancelButtonText: '取消' }
  )
  const rowsReleased = await reserveApi.releaseDue()
  ElMessage.success(`已释放 ${rowsReleased.length} 笔到期保证金`)
  await loadHolds()
}

onMounted(async () => {
  await Promise.all([loadHolds(), loadReleases()])
  // 从结算页点「计提保证金」过来时直接带出批次号
  const batch = route.query.batchNo
  if (batch) {
    batchNo.value = String(batch)
    batchOpen.value = true
  }
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>{{ route.meta?.title || '结算保证金' }}</h2>
              </div>
    </div>

    <div class="summary">
      <div class="s-item">
        <div class="lbl">在扣保证金（按币种）</div>
        <div class="val small">{{ holdingText }}</div>
      </div>
      <div class="s-item warn">
        <div class="lbl">在扣笔数</div>
        <div class="val">{{ holdingCount }}</div>
      </div>
      <div class="s-item">
        <div class="lbl">已释放笔数</div>
        <div class="val">{{ releasedCount }}</div>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="商户号">
            <el-input v-model="filter.merchantNo" clearable style="width: 200px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="filter.status" clearable placeholder="全部状态" style="width: 140px" @change="search">
              <el-option label="在扣" value="HOLDING" />
              <el-option label="已释放" value="RELEASED" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="search">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="query-actions">
          <el-button v-perm="'settlement:run'" @click="openPolicy">留存策略</el-button>
          <el-button v-perm="'settlement:run'" @click="openBatch">批次计提</el-button>
          <el-button v-perm="'settlement:approve'" type="success" plain @click="releaseDue">到期释放</el-button>
          <el-button v-perm="'settlement:run'" type="primary" @click="openAccrue">手工暂扣</el-button>
        </div>
      </div>
    </el-card>

    <el-card class="table-card tabs-card" shadow="never">
      <el-tabs v-model="tab" @tab-change="onTabChange">
        <el-tab-pane label="暂扣记录" name="holds">
          <div class="pane-toolbar">
            <h3>暂扣记录</h3>
            <span class="hint">共 {{ holdState.total }} 条 · 手工 / 风控冻结的释放需风控审批后生效</span>
          </div>
          <el-table v-loading="loading" :data="holds" size="small" stripe>
            <el-table-column label="暂扣号" width="190">
              <template #default="{ row }"><span class="font-mono">{{ row.holdNo }}</span></template>
            </el-table-column>
            <el-table-column label="商户" min-width="200">
              <template #default="{ row }">
                <div>{{ row.merchantName }}</div>
                <div class="muted font-mono">{{ row.merchantNo }}</div>
              </template>
            </el-table-column>
            <el-table-column label="类型" width="110">
              <template #default="{ row }">
                <el-tag size="small" effect="plain">{{ holdTypeText(row.holdType) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="金额" width="150" align="right">
              <template #default="{ row }"><span class="font-mono">{{ money(row.amountMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="reason" label="原因" min-width="260" show-overflow-tooltip />
            <el-table-column label="创建时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="100">
              <template #default="{ row }">
                <template v-if="row.status === 'HOLDING'">
                  <el-button v-if="applying[row.holdNo]" link type="info" size="small" disabled>审批中</el-button>
                  <el-button v-else v-perm="'settlement:approve'" link type="primary" size="small" @click="releaseRow(row)">申请释放</el-button>
                </template>
                <span v-else class="muted">-</span>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              :current-page="holdState.page"
              :page-size="holdState.size"
              :total="holdState.total"
              @current-change="changeHoldPage"
              @size-change="changeHoldSize"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="释放流水" name="releases">
          <div class="pane-toolbar">
            <h3>释放流水</h3>
            <span class="hint">共 {{ relState.total }} 条</span>
          </div>
          <el-table v-loading="releaseLoading" :data="releases" size="small" stripe>
            <el-table-column label="释放号" width="190">
              <template #default="{ row }"><span class="font-mono">{{ row.releaseNo }}</span></template>
            </el-table-column>
            <el-table-column label="暂扣号" width="190">
              <template #default="{ row }"><span class="font-mono">{{ row.holdNo }}</span></template>
            </el-table-column>
            <el-table-column label="释放金额" width="150" align="right">
              <template #default="{ row }"><span class="font-mono">{{ amount(row.amountMinor) }}</span></template>
            </el-table-column>
            <el-table-column label="释放时间" width="170">
              <template #default="{ row }"><span class="muted">{{ time(row.releasedAt) }}</span></template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              :current-page="relState.page"
              :page-size="relState.size"
              :total="relState.total"
              @current-change="changeReleasePage"
              @size-change="changeReleaseSize"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    
    <el-dialog v-model="accrueOpen" title="手工暂扣" width="520px">
      <el-form label-width="100px">
        <el-form-item label="商户号">
          <el-input v-model="accrueForm.merchantNo" placeholder="MER..." />
        </el-form-item>
        <el-form-item label="结算币种">
          <el-select v-model="accrueForm.currency" style="width: 140px">
            <el-option v-for="c in CURRENCIES" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="金额">
          <el-input-number v-model="accrueForm.amountYuan" :min="0.01" :precision="2" :step="100" style="width: 200px" />
          <span class="muted" style="margin-left: 8px">{{ accrueForm.currency }}</span>
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="accrueForm.holdType" style="width: 180px">
            <el-option v-for="t in HOLD_TYPES" :key="t.value" :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="原因">
          <el-input v-model="accrueForm.reason" maxlength="200" placeholder="风控核查、拒付预扣、人工留存" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="accrueOpen = false">取消</el-button>
        <el-button type="primary" :loading="accrueSaving" @click="submitAccrue">确认暂扣</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="policyOpen" title="留存策略" width="520px">
      <el-form label-width="110px">
        <el-form-item label="商户号">
          <el-input v-model="policyForm.merchantNo" placeholder="MER..." />
        </el-form-item>
        <el-form-item label="留存比例">
          <el-input-number v-model="policyForm.ratePercent" :min="0" :max="100" :precision="2" :step="0.5" style="width: 160px" />
          <span class="muted" style="margin-left: 8px">%</span>
        </el-form-item>
        <el-form-item label="观察天数">
          <el-input-number v-model="policyForm.holdDays" :min="0" :max="365" :step="1" style="width: 160px" />
          <span class="muted" style="margin-left: 8px">天</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="policyOpen = false">取消</el-button>
        <el-button type="primary" :loading="policySaving" @click="submitPolicy">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="batchOpen" title="按批次计提保证金" width="480px">
      <el-form label-width="100px">
        <el-form-item label="批次号">
          <el-input v-model="batchNo" placeholder="STL20261210-CH_US_CARD-USD" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="batchOpen = false">取消</el-button>
        <el-button type="primary" :loading="batchSaving" @click="submitBatch">计提</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.summary {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  margin-bottom: 12px;
}

.s-item {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 14px 16px;
}

.s-item .lbl {
  font-size: 12px;
  color: var(--muted);
}

.s-item .val {
  margin-top: 4px;
  font-size: 22px;
  font-weight: 700;
  font-family: 'SF Mono', Consolas, monospace;
}

.s-item .val.small {
  font-size: 16px;
  font-weight: 600;
}

.s-item.warn .val {
  color: var(--warn);
}
</style>

