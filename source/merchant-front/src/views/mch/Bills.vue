<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import mchApi from '@/api/mch'
import { hasPerm } from '@/lib/auth'
import { channelName, money, time } from '@/lib/format'

/**
 * 商户对账与账单。
 *
 * 三块内容对应商户每月必做的三件事：核对结算单、确认打款到账、下载交易账单入账。
 * 账单口径与平台清算一致（同一批 settlement_item 汇总），不做二次加工。
 */
const tab = ref('statements')
const loading = ref(false)
const statements = ref([])
const payouts = ref([])
const month = ref(new Date().toISOString().slice(0, 7))
const downloading = ref(false)
const exporting = ref(false)
const exportDays = ref(30)

/** 交易明细导出：和交易页同条件，财务直接进 Excel 对账 */
async function exportPayments() {
  exporting.value = true
  try {
    const blob = await mchApi.exportPayments({ days: exportDays.value })
    const url = URL.createObjectURL(blob instanceof Blob ? blob : new Blob([blob]))
    const a = document.createElement('a')
    a.href = url
    a.download = `交易明细-近${exportDays.value}天.csv`
    a.click()
    URL.revokeObjectURL(url)
    ElMessage.success('交易明细已开始下载')
  } finally {
    exporting.value = false
  }
}

const canExport = computed(() => hasPerm('mch:bill:export'))

async function load() {
  loading.value = true
  try {
    const [s, p] = await Promise.all([mchApi.statements(), mchApi.payouts()])
    statements.value = s
    payouts.value = p
  } finally {
    loading.value = false
  }
}

async function downloadBill() {
  if (!month.value) {
    ElMessage.warning('请选择账单月份')
    return
  }
  downloading.value = true
  try {
    const blob = await mchApi.bill(month.value)
    const url = URL.createObjectURL(blob instanceof Blob ? blob : new Blob([blob]))
    const a = document.createElement('a')
    a.href = url
    a.download = `交易账单-${month.value}.csv`
    a.click()
    URL.revokeObjectURL(url)
    ElMessage.success('账单已开始下载')
  } finally {
    downloading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page mch-page">
    <div class="page-head">
      <div>
        <h2>对账与账单</h2>
        <p class="sub">结算单是清算批次里属于你的一份；打款是钱从平台落到结算卡的记录；账单用于财务入账。</p>
      </div>
    </div>

    <el-card class="tabs-card" shadow="never">
      <el-tabs v-model="tab">
        <el-tab-pane label="结算单" name="statements">
          <div class="pane-toolbar">
            <span class="hint">共 {{ statements.length }} 份</span>
            <span v-if="statements.length" class="hint">
              最近一份净额 {{ money(statements[0].netMinor, statements[0].currency) }}
            </span>
          </div>
          <el-table v-loading="loading" :data="statements" stripe>
            <el-table-column label="结算日期" width="120">
              <template #default="{ row }">{{ row.settleDate }}</template>
            </el-table-column>
            <el-table-column label="清算批次" min-width="170">
              <template #default="{ row }"><span class="mono">{{ row.batchNo }}</span></template>
            </el-table-column>
            <el-table-column label="通道" min-width="150">
              <template #default="{ row }">{{ channelName(row.channelCode) }}</template>
            </el-table-column>
            <el-table-column label="交易额" width="140" align="right">
              <template #default="{ row }">{{ money(row.grossMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column label="通道成本" width="130" align="right">
              <template #default="{ row }">{{ money(row.channelCostMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column label="结算净额" width="140" align="right">
              <template #default="{ row }"><b>{{ money(row.netMinor, row.currency) }}</b></template>
            </el-table-column>
            <el-table-column label="笔数" width="80" align="right">
              <template #default="{ row }">{{ row.itemCount }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!statements.length" class="empty">还没有结算单，交易清算后会自动生成</div>
        </el-tab-pane>

        <el-tab-pane label="打款记录" name="payouts">
          <div class="pane-toolbar">
            <span class="hint">共 {{ payouts.length }} 笔</span>
          </div>
          <el-table v-loading="loading" :data="payouts" stripe>
            <el-table-column label="打款单号" min-width="190">
              <template #default="{ row }"><span class="mono">{{ row.payoutNo }}</span></template>
            </el-table-column>
            <el-table-column label="金额" width="160" align="right">
              <template #default="{ row }">{{ money(row.amountMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column label="打款时间" width="180">
              <template #default="{ row }">{{ time(row.createdAt) }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!payouts.length" class="empty">还没有打款记录</div>
        </el-tab-pane>

        <el-tab-pane label="账单下载" name="bills">
          <div class="bill-box">
            <div class="bill-form">
              <div class="bill-label">交易账单</div>
              <p class="hint">
                按自然月导出本商户全部交易，列为交易时间、商户订单号、平台单号、交易金额、结算金额、手续费、状态，
                可直接用 Excel 打开并入账。
              </p>
              <div class="bill-actions">
                <el-date-picker
                  v-model="month"
                  type="month"
                  value-format="YYYY-MM"
                  placeholder="选择月份"
                  :clearable="false"
                  style="width: 160px"
                />
                <el-button
                  :disabled="!canExport"
                  :loading="downloading"
                  type="primary"
                  @click="downloadBill"
                >
                  下载 CSV
                </el-button>
              </div>
              <p v-if="!canExport" class="hint">当前岗位没有账单下载权限，请联系商户管理员开通。</p>
            </div>

            <div class="bill-form bill-form--split">
              <div class="bill-label">交易明细</div>
              <p class="hint">
                按时间窗口导出逐笔明细（含手续费、结算金额、渠道、支付方式），用于和自家订单表逐笔勾对。
              </p>
              <div class="bill-actions">
                <el-select v-model="exportDays" style="width: 130px">
                  <el-option :value="7" label="近 7 天" />
                  <el-option :value="30" label="近 30 天" />
                  <el-option :value="90" label="近 90 天" />
                </el-select>
                <el-button
                  :disabled="!canExport"
                  :loading="exporting"
                  @click="exportPayments"
                >
                  导出明细 CSV
                </el-button>
              </div>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<style scoped>
.mch-page {
  max-width: 1280px;
}

.bill-box {
  padding: 22px 20px 28px;
}

.bill-form {
  max-width: 560px;
}

.bill-form--split {
  margin-top: 26px;
  padding-top: 22px;
  border-top: 1px dashed var(--his-line);
}

.bill-label {
  font-size: 14px;
  font-weight: 600;
  color: #134b77;
  margin-bottom: 6px;
}

.bill-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 14px;
}

.empty {
  padding: 26px;
  text-align: center;
  color: var(--his-muted);
  font-size: 13px;
}
</style>