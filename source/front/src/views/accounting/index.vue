<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import accountingApi from '@/api/accounting'
import { hasPerm } from '@/lib/auth'
import { amount, money, time, statusType, bizTypeText } from '@/lib/format'

const tab = ref('vouchers')

// ---------------------------------------------------------------- 凭证
const vouchers = reactive({ rows: [], total: 0, page: 1, size: 20, periodCode: '', bizType: '' })
const lines = ref([])
const activeVoucher = ref('')

async function loadVouchers() {
  const res = await accountingApi.vouchers({
    periodCode: vouchers.periodCode || undefined,
    bizType: vouchers.bizType || undefined,
    page: vouchers.page, size: vouchers.size
  })
  vouchers.rows = res.records || []
  vouchers.total = res.total || 0
}

async function showLines(row) {
  activeVoucher.value = row.voucherNo
  lines.value = await accountingApi.lines(row.voucherNo)
}

async function issueToday() {
  const res = await accountingApi.issue()
  ElMessage.success(`已生成 ${res.created} 张凭证`)
  await loadVouchers()
}

// ---------------------------------------------------------------- 科目余额
const balances = ref([])
const balanceCurrency = ref('')

async function loadBalances() {
  balances.value = await accountingApi.balances(balanceCurrency.value || undefined)
}

// ---------------------------------------------------------------- 调账
const adjustments = reactive({ rows: [], total: 0, page: 1, size: 20, status: '' })
const adjustDialog = reactive({
  open: false,
  form: { adjustType: 'MANUAL', accountNo: 'A-ADJUST:PLATFORM', direction: 'DEBIT', amountMinor: 0, currency: 'USD', reason: '', merchantNo: '', bizDate: '' }
})

async function loadAdjustments() {
  const res = await accountingApi.adjustments({
    status: adjustments.status || undefined, page: adjustments.page, size: adjustments.size
  })
  adjustments.rows = res.records || []
  adjustments.total = res.total || 0
}

async function submitAdjust() {
  if (!adjustDialog.form.reason) {
    ElMessage.warning('调账原因必填')
    return
  }
  await accountingApi.createAdjustment({ ...adjustDialog.form, amountMinor: Number(adjustDialog.form.amountMinor) })
  ElMessage.success('调账申请已提交，待审批')
  adjustDialog.open = false
  await loadAdjustments()
}

async function audit(row, approve) {
  const label = approve ? '通过' : '驳回'
  const { value } = await ElMessageBox.prompt(`确认${label}该调账？可填写审批意见`, `${label}调账`, {
    inputPlaceholder: '审批意见（可空）', confirmButtonText: label, cancelButtonText: '取消'
  })
  await accountingApi.auditAdjustment(row.adjustNo, approve, value || '')
  ElMessage.success(`已${label}`)
  await loadAdjustments()
}

onMounted(async () => {
  await loadVouchers()
  await loadBalances()
  await loadAdjustments()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div><h2>会计中心</h2></div>
      <div class="toolbar">
        <el-button v-if="hasPerm('accounting:post')" type="primary" @click="issueToday">补今日凭证</el-button>
      </div>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="记账凭证" name="vouchers">
        <el-card shadow="never">
          <el-form :inline="true" size="small">
            <el-form-item label="会计期间">
              <el-input v-model="vouchers.periodCode" placeholder="2026-12" style="width: 120px" />
            </el-form-item>
            <el-form-item label="业务类型">
              <el-select v-model="vouchers.bizType" clearable style="width: 150px">
                <el-option label="收款" value="CAPTURE" />
                <el-option label="退款" value="REFUND" />
                <el-option label="清算" value="SETTLE" />
                <el-option label="调账" value="ADJUST" />
              </el-select>
            </el-form-item>
            <el-form-item><el-button type="primary" @click="loadVouchers">查询</el-button></el-form-item>
          </el-form>

          <div class="split">
            <el-table :data="vouchers.rows" size="small" stripe highlight-current-row @row-click="showLines" style="flex: 1">
              <el-table-column prop="voucherNo" label="凭证号" min-width="170" />
              <el-table-column prop="voucherDate" label="日期" width="110" />
              <el-table-column label="业务" width="100">
                <template #default="{ row }">{{ bizTypeText(row.bizType) }}</template>
              </el-table-column>
              <el-table-column label="借方" width="120">
                <template #default="{ row }">{{ amount(row.totalDebitMinor, row.currency) }}</template>
              </el-table-column>
              <el-table-column label="贷方" width="120">
                <template #default="{ row }">{{ amount(row.totalCreditMinor, row.currency) }}</template>
              </el-table-column>
              <el-table-column prop="entryCount" label="行数" width="70" />
              <el-table-column label="状态" width="90">
                <template #default="{ row }"><el-tag size="small" :type="statusType(row.status)">{{ statusType(row.status) === 'success' ? '已记账' : row.status }}</el-tag></template>
              </el-table-column>
            </el-table>

            <el-card shadow="never" class="lines-card">
              <div class="card-head">
                <h4>分录</h4>
                <span class="hint">{{ activeVoucher || '—' }}</span>
              </div>
              <el-table :data="lines" size="small" border max-height="420">
                <el-table-column prop="lineNo" label="#" width="46" />
                <el-table-column prop="accountNo" label="科目" min-width="180" />
                <el-table-column label="方向" width="70">
                  <template #default="{ row }">
                    <el-tag size="small" :type="row.direction === 'DEBIT' ? 'warning' : 'info'">
                      {{ row.direction === 'DEBIT' ? '借' : '贷' }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="金额" width="120">
                  <template #default="{ row }">{{ amount(row.amountMinor, row.currency) }}</template>
                </el-table-column>
              </el-table>
            </el-card>
          </div>

          <div class="list-footer">
            <ListPager
              :current-page="vouchers.page"
              :page-size="vouchers.size"
              :total="vouchers.total"
              @current-change="p => { vouchers.page = p; loadVouchers() }"
              :sizes="[]"
            />
          </div>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="科目余额" name="balances">
        <el-card shadow="never">
          <el-form :inline="true" size="small">
            <el-form-item label="币种"><el-input v-model="balanceCurrency" placeholder="全部" style="width: 100px" /></el-form-item>
            <el-form-item><el-button type="primary" @click="loadBalances">查询</el-button></el-form-item>
          </el-form>
          <el-table :data="balances" size="small" stripe>
            <el-table-column prop="accountNo" label="科目" min-width="220" />
            <el-table-column prop="currency" label="币种" width="80" />
            <el-table-column label="借方发生额" width="150">
              <template #default="{ row }">{{ amount(row.debitMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column label="贷方发生额" width="150">
              <template #default="{ row }">{{ amount(row.creditMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column label="余额" width="150">
              <template #default="{ row }"><strong>{{ money(row.balanceMinor, row.currency) }}</strong></template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="调账" name="adjustments">
        <el-card shadow="never">
          <div class="card-head">
            <div>
              <el-select v-model="adjustments.status" clearable placeholder="全部状态" size="small" style="width: 140px" @change="loadAdjustments">
                <el-option label="待审批" value="PENDING" />
                <el-option label="已记账" value="POSTED" />
                <el-option label="已驳回" value="REJECTED" />
              </el-select>
            </div>
            <el-button v-if="hasPerm('accounting:adjust')" type="primary" size="small" @click="adjustDialog.open = true">发起调账</el-button>
          </div>

          <el-table :data="adjustments.rows" size="small" stripe>
            <el-table-column prop="adjustNo" label="调账单号" min-width="170" />
            <el-table-column prop="adjustType" label="类型" width="100" />
            <el-table-column prop="accountNo" label="科目" min-width="180" />
            <el-table-column label="方向" width="70">
              <template #default="{ row }">{{ row.direction === 'DEBIT' ? '借' : '贷' }}</template>
            </el-table-column>
            <el-table-column label="金额" width="130">
              <template #default="{ row }">{{ money(row.amountMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column prop="reason" label="原因" min-width="200" show-overflow-tooltip />
            <el-table-column prop="applyBy" label="申请人" width="110" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }"><el-tag size="small" :type="statusType(row.status)">{{ statusType(row.status) === 'warning' ? '待审批' : statusType(row.status) === 'success' ? '已记账' : '已驳回' }}</el-tag></template>
            </el-table-column>
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <template v-if="row.status === 'PENDING' && hasPerm('accounting:approve')">
                  <el-button link type="success" @click="audit(row, true)">通过</el-button>
                  <el-button link type="danger" @click="audit(row, false)">驳回</el-button>
                </template>
                <span v-else class="hint">{{ row.voucherNo || '—' }}</span>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="adjustDialog.open" title="发起调账" width="560px">
      <el-form label-width="90px" size="small">
        <el-form-item label="类型">
          <el-select v-model="adjustDialog.form.adjustType" style="width: 180px">
            <el-option label="人工调账" value="MANUAL" />
            <el-option label="短款" value="SHORT" />
            <el-option label="长款" value="LONG" />
            <el-option label="费用更正" value="FEE_FIX" />
            <el-option label="汇兑损益" value="FX_DIFF" />
          </el-select>
        </el-form-item>
        <el-form-item label="科目"><el-input v-model="adjustDialog.form.accountNo" /></el-form-item>
        <el-form-item label="方向 / 金额">
          <el-radio-group v-model="adjustDialog.form.direction">
            <el-radio-button label="DEBIT">借</el-radio-button>
            <el-radio-button label="CREDIT">贷</el-radio-button>
          </el-radio-group>
          <el-input-number v-model="adjustDialog.form.amountMinor" :min="1" style="margin-left: 12px" />
        </el-form-item>
        <el-form-item label="币种 / 商户">
          <el-input v-model="adjustDialog.form.currency" style="width: 100px" />
          <el-input v-model="adjustDialog.form.merchantNo" placeholder="商户号，可空" style="width: 180px; margin-left: 8px" />
        </el-form-item>
        <el-form-item label="业务日期">
          <el-date-picker v-model="adjustDialog.form.bizDate" value-format="YYYY-MM-DD" style="width: 160px" />
        </el-form-item>
        <el-form-item label="原因"><el-input v-model="adjustDialog.form.reason" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adjustDialog.open = false">取消</el-button>
        <el-button type="primary" @click="submitAdjust">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.split { display: flex; gap: 12px; align-items: flex-start; }
.lines-card { width: 46%; }
</style>