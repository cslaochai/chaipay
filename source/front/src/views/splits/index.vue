<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import splitApi from '@/api/split'
import { amount, time } from '@/lib/format'

const loading = ref(false)
const running = ref(false)
const rules = ref([])
const records = ref([])
const settlements = ref([])
const receiverMap = ref({})
const merchantKw = ref('')
const intentNo = ref('')

const dialog = reactive({
  open: false,
  submitting: false,
  form: { merchantNo: 'MERCN1740', ruleName: '平台+供应商分账', basis: 'GROSS', receivers: [] }
})

const TYPE_TEXT = { PLATFORM: '平台', SUPPLIER: '供应商', AGENT: '代理商' }

function emptyReceiver(sort) {
  return { receiverNo: '', receiverName: '', receiverType: 'SUPPLIER', settleAccountNo: '', ratioBp: 0, fixedMinor: 0, sortNo: sort }
}

async function load() {
  loading.value = true
  try {
    rules.value = (await splitApi.rules(50)) || []
    for (const r of rules.value) {
      receiverMap.value[r.ruleNo] = (await splitApi.receivers(r.ruleNo)) || []
    }
    await loadRecords()
  } finally {
    loading.value = false
  }
}

async function loadRecords() {
  records.value = (await splitApi.records(merchantKw.value || undefined, 100)) || []
  settlements.value = (await splitApi.settlements(undefined, 100)) || []
}

/** 生成接收方结算单：把待结算明细按接收方汇总到今天。 */
async function doSettle() {
  running.value = true
  try {
    const rows = await splitApi.settle()
    if (!rows.length) {
      ElMessage.info('没有待结算的分账明细')
    } else {
      ElMessage.success(`生成 ${rows.length} 张结算单`)
    }
    await loadRecords()
  } catch (e) {
    ElMessage.error(e?.message || '结算失败')
  } finally {
    running.value = false
  }
}

/** 打款：只允许 PENDING。 */
async function paySettlement(row) {
  try {
    await splitApi.paySettlement(row.settleNo)
    ElMessage.success(`${row.receiverName} 已打款`)
    await loadRecords()
  } catch (e) {
    ElMessage.error(e?.message || '打款失败')
  }
}

function openRule() {
  dialog.form = { merchantNo: 'MERCN1740', ruleName: '平台+供应商分账', basis: 'GROSS', receivers: [emptyReceiver(1), emptyReceiver(2)] }
  dialog.open = true
}

function addReceiver() {
  dialog.form.receivers.push(emptyReceiver(dialog.form.receivers.length + 1))
}

function removeReceiver(i) {
  dialog.form.receivers.splice(i, 1)
  dialog.form.receivers.forEach((r, idx) => (r.sortNo = idx + 1))
}

function totalBp() {
  return dialog.form.receivers.reduce((s, r) => s + Number(r.ratioBp || 0), 0)
}

async function submitRule() {
  const f = dialog.form
  if (!f.receivers.length) {
    ElMessage.warning('至少添加一个接收方')
    return
  }
  if (totalBp() > 10000) {
    ElMessage.warning('接收方比例合计不能超过 100%')
    return
  }
  dialog.submitting = true
  try {
    await splitApi.createRule(f)
    ElMessage.success('规则已创建')
    dialog.open = false
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '创建失败')
  } finally {
    dialog.submitting = false
  }
}

async function closeRule(row) {
  try {
    await splitApi.closeRule(row.ruleNo)
    ElMessage.success('规则已关闭')
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '关闭失败')
  }
}

async function execute() {
  if (!intentNo.value) {
    ElMessage.warning('请填写支付单号')
    return
  }
  running.value = true
  try {
    const parts = await splitApi.execute(intentNo.value)
    const total = parts.reduce((s, p) => s + Number(p.amountMinor || 0), 0)
    ElMessage.success(`已拆 ${parts.length} 份，合计 ${amount(total, parts[0]?.currency || 'CNY')}`)
    await loadRecords()
  } catch (e) {
    ElMessage.error(e?.message || '分账失败')
  } finally {
    running.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>分账</h2>
        <span class="hint">支付成功后按商户规则把金额拆给平台、供应商、代理，余额留给商户</span>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button type="primary" @click="openRule">新建规则</el-button>
      </div>
    </div>

    <el-card class="table-card mb-3" shadow="never">
      <div class="card-head">
        <h3>分账规则</h3>
        <span class="hint">同商户新规则会顶掉旧规则</span>
      </div>
      <el-table v-loading="loading" :data="rules" size="small" stripe>
        <el-table-column class-name="font-mono" prop="ruleNo" label="规则号" min-width="180" />
        <el-table-column prop="merchantNo" label="商户号" width="130" />
        <el-table-column prop="ruleName" label="名称" min-width="160" />
        <el-table-column label="基数" width="110">
          <template #default="{ row }">{{ row.basis === 'NET' ? '扣费后' : '订单金额' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'ACTIVE' ? 'success' : 'info'">{{ row.status === 'ACTIVE' ? '生效' : '已关闭' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="接收方" min-width="260">
          <template #default="{ row }">
            <span class="muted">
              {{ (receiverMap[row.ruleNo] || []).map(r => `${r.receiverName} ${(r.ratioBp / 100).toFixed(2)}%`).join(' · ') || '-' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="90">
          <template #default="{ row }">
            <el-button v-if="row.status === 'ACTIVE'" link type="danger" size="small" @click="closeRule(row)">关闭</el-button>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card class="table-card mb-3" shadow="never">
      <div class="card-head">
        <h3>执行分账</h3>
      </div>
      <div class="query-row">
        <el-input v-model="intentNo" clearable placeholder="支付单号，如 CHP20261214..." style="width: 340px" @keyup.enter="execute" />
        <el-button type="primary" :loading="running" @click="execute">执行</el-button>
        <span class="hint">同一笔重复执行只会返回首次结果</span>
      </div>
    </el-card>

    <el-card class="table-card" shadow="never">
      <div class="card-head">
        <h3>分账明细</h3>
        <div class="query-row">
          <el-input v-model="merchantKw" clearable placeholder="商户号，留空看全部" style="width: 200px" @keyup.enter="loadRecords" />
          <el-button size="small" type="primary" @click="loadRecords">查询</el-button>
        </div>
      </div>
      <el-table :data="records" size="small" stripe>
        <el-table-column class-name="font-mono" prop="splitNo" label="分账单号" min-width="190" />
        <el-table-column class-name="font-mono" prop="intentNo" label="支付单号" min-width="190" />
        <el-table-column prop="merchantNo" label="商户号" width="130" />
        <el-table-column prop="receiverName" label="接收方" min-width="130" />
        <el-table-column label="类型" width="90">
          <template #default="{ row }">{{ TYPE_TEXT[row.receiverType] || row.receiverType }}</template>
        </el-table-column>
        <el-table-column label="金额" align="right" width="140">
          <template #default="{ row }"><span class="num">{{ amount(row.amountMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'SETTLED' ? 'success' : 'warning'">{{ row.status === 'SETTLED' ? '已结算' : '待结算' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card class="table-card" shadow="never">
      <div class="card-head">
        <h3>接收方结算</h3>
        <div class="query-row">
          <el-button type="primary" size="small" :loading="running" @click="doSettle">生成结算单</el-button>
          <span class="hint">把待结算明细按接收方汇总到今天</span>
        </div>
      </div>
      <el-table :data="settlements" size="small" stripe>
        <el-table-column class-name="font-mono" prop="settleNo" label="结算单号" min-width="190" />
        <el-table-column prop="receiverName" label="接收方" min-width="130" />
        <el-table-column label="类型" width="90">
          <template #default="{ row }">{{ TYPE_TEXT[row.receiverType] || row.receiverType }}</template>
        </el-table-column>
        <el-table-column prop="settleDate" label="结算日" width="110" />
        <el-table-column label="笔数" width="80" align="right">
          <template #default="{ row }"><span class="num">{{ row.recordCount }}</span></template>
        </el-table-column>
        <el-table-column label="金额" align="right" width="150">
          <template #default="{ row }"><span class="num">{{ amount(row.amountMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'PAID' ? 'success' : 'warning'">{{ row.status === 'PAID' ? '已打款' : '待打款' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="打款时间" width="160">
          <template #default="{ row }"><span class="muted">{{ row.paidAt ? time(row.paidAt) : '-' }}</span></template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="90">
          <template #default="{ row }">
            <el-button v-if="row.status === 'PENDING'" link type="primary" size="small" @click="paySettlement(row)">打款</el-button>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialog.open" title="新建分账规则" width="720px">
      <el-form label-width="90px">
        <el-form-item label="商户号"><el-input v-model="dialog.form.merchantNo" style="width: 200px" /></el-form-item>
        <el-form-item label="规则名称"><el-input v-model="dialog.form.ruleName" style="width: 280px" /></el-form-item>
        <el-form-item label="分账基数">
          <el-radio-group v-model="dialog.form.basis">
            <el-radio label="GROSS">订单金额</el-radio>
            <el-radio label="NET">扣费后金额</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="接收方">
          <div class="recv-box">
            <div v-for="(r, i) in dialog.form.receivers" :key="i" class="recv-row">
              <el-input v-model="r.receiverName" placeholder="名称" style="width: 130px" />
              <el-select v-model="r.receiverType" style="width: 110px">
                <el-option label="平台" value="PLATFORM" />
                <el-option label="供应商" value="SUPPLIER" />
                <el-option label="代理商" value="AGENT" />
              </el-select>
              <el-input-number v-model="r.ratioBp" :min="0" :max="10000" :step="100" style="width: 130px" />
              <span class="muted">万分比</span>
              <el-input-number v-model="r.fixedMinor" :min="0" :step="100" style="width: 130px" />
              <span class="muted">分</span>
              <el-button link type="danger" :disabled="dialog.form.receivers.length <= 1" @click="removeReceiver(i)">删除</el-button>
            </div>
            <div class="recv-foot">
              <el-button size="small" @click="addReceiver">+ 接收方</el-button>
              <span class="hint">比例合计 {{ (totalBp() / 100).toFixed(2) }}%，剩余归商户</span>
            </div>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.open = false">取消</el-button>
        <el-button type="primary" :loading="dialog.submitting" @click="submitRule">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.query-row {
  display: flex;
  gap: 8px;
  align-items: center;
}
.recv-box {
  width: 100%;
}
.recv-row {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-bottom: 8px;
}
.recv-foot {
  display: flex;
  gap: 12px;
  align-items: center;
}
</style>