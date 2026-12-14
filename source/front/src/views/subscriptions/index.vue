<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import subscriptionApi from '@/api/subscription'
import { amount, time, statusText, statusType, currencyFull } from '@/lib/format'

const tab = ref('plans')
const loading = ref(false)
const running = ref(false)
const plans = ref([])
const mandates = ref([])
const charges = ref([])
const chargeMandate = ref('')

/** 套餐表单：周期用 DAY / MONTH 两种，金额按分填，页面提示里换算成元 */
const planDialog = reactive({
  open: false,
  submitting: false,
  form: { merchantNo: 'M20260001', planName: '', amountYuan: 19.9, currency: 'CNY', periodUnit: 'MONTH', periodCount: 1, trialDays: 0 }
})

const subDialog = reactive({
  open: false,
  submitting: false,
  form: { planNo: '', customerRef: '', payMethod: 'CARD' }
})

const MANDATE_STATUS = {
  ACTIVE: { text: '代扣中', type: 'success' },
  PAUSED: { text: '已暂停', type: 'warning' },
  CANCELLED: { text: '已解约', type: 'info' }
}

const PERIOD_TEXT = { DAY: '天', MONTH: '个月' }

async function load() {
  loading.value = true
  try {
    const [p, m] = await Promise.all([subscriptionApi.plans(100), subscriptionApi.mandates(200)])
    plans.value = p || []
    mandates.value = m || []
    if (tab.value === 'charges') await loadCharges()
  } finally {
    loading.value = false
  }
}

async function loadCharges() {
  charges.value = (await subscriptionApi.charges(chargeMandate.value || undefined, 200)) || []
}

function openPlan() {
  planDialog.form = { merchantNo: 'M20260001', planName: '', amountYuan: 19.9, currency: 'CNY', periodUnit: 'MONTH', periodCount: 1, trialDays: 0 }
  planDialog.open = true
}

async function submitPlan() {
  const f = planDialog.form
  const minor = Math.round(Number(f.amountYuan || 0) * 100)
  if (minor <= 0) {
    ElMessage.warning('每期金额必须大于 0')
    return
  }
  planDialog.submitting = true
  try {
    await subscriptionApi.createPlan({
      merchantNo: f.merchantNo,
      planName: f.planName || '默认套餐',
      amountMinor: minor,
      currency: f.currency,
      periodUnit: f.periodUnit,
      periodCount: f.periodCount,
      trialDays: f.trialDays
    })
    ElMessage.success('套餐已创建')
    planDialog.open = false
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '创建失败')
  } finally {
    planDialog.submitting = false
  }
}

function openSubscribe(row) {
  subDialog.form = { planNo: row.planNo, customerRef: '', payMethod: 'CARD' }
  subDialog.open = true
}

async function submitSubscribe() {
  const f = subDialog.form
  if (!f.customerRef) {
    ElMessage.warning('请填写客户标识')
    return
  }
  subDialog.submitting = true
  try {
    await subscriptionApi.subscribe(f)
    ElMessage.success('签约成功，到期后自动扣款')
    subDialog.open = false
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '签约失败')
  } finally {
    subDialog.submitting = false
  }
}

async function changeMandate(row, action) {
  const done = { pause: '已暂停代扣', resume: '已恢复代扣', cancel: '已解约' }[action]
  try {
    await subscriptionApi.changeMandate(row.mandateNo, action)
    ElMessage.success(done)
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '操作失败')
  }
}

async function runBilling() {
  running.value = true
  try {
    const r = await subscriptionApi.run(100)
    ElMessage.success(`到期 ${r.due} 笔：成功 ${r.success}、失败 ${r.failed}、暂停 ${r.paused}`)
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '跑批失败')
  } finally {
    running.value = false
  }
}

async function switchTab(name) {
  if (name === 'charges') await loadCharges()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>订阅代扣</h2>
        <span class="hint">套餐 → 签约 → 按期扣款；失败次日重试，连续三次失败自动暂停</span>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button type="primary" :loading="running" @click="runBilling">立即跑批</el-button>
      </div>
    </div>

    <el-card class="table-card" shadow="never">
      <el-tabs v-model="tab" @tab-change="switchTab">
        <el-tab-pane label="套餐" name="plans">
          <div class="card-head">
            <h3>订阅套餐</h3>
            <el-button type="primary" size="small" @click="openPlan">新建套餐</el-button>
          </div>
          <el-table v-loading="loading" :data="plans" size="small" stripe>
            <el-table-column class-name="font-mono" prop="planNo" label="套餐号" min-width="190" />
            <el-table-column prop="planName" label="名称" min-width="140" />
            <el-table-column prop="merchantNo" label="商户号" width="130" />
            <el-table-column label="每期金额" align="right" width="150">
              <template #default="{ row }"><span class="num">{{ amount(row.amountMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="周期" width="110">
              <template #default="{ row }">每 {{ row.periodCount }}{{ PERIOD_TEXT[row.periodUnit] || row.periodUnit }}</template>
            </el-table-column>
            <el-table-column label="试用" width="90">
              <template #default="{ row }">{{ row.trialDays ? row.trialDays + ' 天' : '无' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'ACTIVE' ? 'success' : 'info'">{{ row.status === 'ACTIVE' ? '生效' : '已关闭' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="90">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openSubscribe(row)">签约</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="代扣授权" name="mandates">
          <div class="card-head">
            <h3>代扣授权</h3>
            <span class="hint">共 {{ mandates.length }} 条</span>
          </div>
          <el-table v-loading="loading" :data="mandates" size="small" stripe>
            <el-table-column class-name="font-mono" prop="mandateNo" label="授权号" min-width="190" />
            <el-table-column prop="customerRef" label="客户标识" min-width="150" />
            <el-table-column prop="planNo" label="套餐号" min-width="180" />
            <el-table-column label="扣款方式" width="100">
              <template #default="{ row }">{{ row.payMethod === 'CARD' ? '银行卡' : '账户' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="MANDATE_STATUS[row.status]?.type || 'info'">{{ MANDATE_STATUS[row.status]?.text || statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="失败次数" width="90" align="right">
              <template #default="{ row }"><span class="num">{{ row.retryCount || 0 }}</span></template>
            </el-table-column>
            <el-table-column label="下次扣款" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.nextChargeAt) }}</span></template>
            </el-table-column>
            <el-table-column label="上次扣款" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.lastChargeAt) || '-' }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="180">
              <template #default="{ row }">
                <el-button v-if="row.status === 'ACTIVE'" link type="warning" size="small" @click="changeMandate(row, 'pause')">暂停</el-button>
                <el-button v-if="row.status === 'PAUSED'" link type="primary" size="small" @click="changeMandate(row, 'resume')">恢复</el-button>
                <el-button v-if="row.status !== 'CANCELLED'" link type="danger" size="small" @click="changeMandate(row, 'cancel')">解约</el-button>
                <span v-if="row.status === 'CANCELLED'" class="muted">已终止</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="扣款记录" name="charges">
          <div class="card-head">
            <h3>扣款记录</h3>
            <div class="query-row">
              <el-input v-model="chargeMandate" clearable placeholder="授权号，留空看全部" style="width: 260px" @keyup.enter="loadCharges" />
              <el-button type="primary" size="small" @click="loadCharges">查询</el-button>
            </div>
          </div>
          <el-table v-loading="loading" :data="charges" size="small" stripe>
            <el-table-column class-name="font-mono" prop="chargeNo" label="扣款单号" min-width="190" />
            <el-table-column class-name="font-mono" prop="mandateNo" label="授权号" min-width="190" />
            <el-table-column label="金额" align="right" width="140">
              <template #default="{ row }"><span class="num">{{ amount(row.amountMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="第几次" width="90" align="right">
              <template #default="{ row }"><span class="num">{{ row.attemptNo }}</span></template>
            </el-table-column>
            <el-table-column label="结果" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'SUCCESS' ? 'success' : 'danger'">{{ row.status === 'SUCCESS' ? '成功' : '失败' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="支付流水 / 失败原因" min-width="240">
              <template #default="{ row }">
                <span v-if="row.status === 'SUCCESS'" class="font-mono">{{ row.paymentRef }}</span>
                <span v-else class="bad">{{ row.failReason }}</span>
              </template>
            </el-table-column>
            <el-table-column label="扣款时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.billedAt) }}</span></template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="planDialog.open" title="新建订阅套餐" width="480px">
      <el-form label-width="96px">
        <el-form-item label="商户号"><el-input v-model="planDialog.form.merchantNo" /></el-form-item>
        <el-form-item label="套餐名称"><el-input v-model="planDialog.form.planName" placeholder="如 视频会员月卡" /></el-form-item>
        <el-form-item label="每期金额">
          <el-input v-model.number="planDialog.form.amountYuan" style="width: 160px"><template #append>元</template></el-input>
        </el-form-item>
        <el-form-item label="币种">
          <el-select v-model="planDialog.form.currency" style="width: 160px">
            <el-option label="CNY 人民币" value="CNY" />
            <el-option label="USD 美元" value="USD" />
            <el-option label="SGD 新加坡元" value="SGD" />
          </el-select>
        </el-form-item>
        <el-form-item label="扣款周期">
          <el-input-number v-model="planDialog.form.periodCount" :min="1" :max="36" style="width: 110px" />
          <el-select v-model="planDialog.form.periodUnit" style="width: 110px; margin-left: 8px">
            <el-option label="个月" value="MONTH" />
            <el-option label="天" value="DAY" />
          </el-select>
        </el-form-item>
        <el-form-item label="试用天数">
          <el-input-number v-model="planDialog.form.trialDays" :min="0" :max="90" style="width: 110px" />
          <span class="muted" style="margin-left: 8px">0 表示签约即扣</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="planDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="planDialog.submitting" @click="submitPlan">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="subDialog.open" title="签约代扣" width="460px">
      <el-form label-width="96px">
        <el-form-item label="套餐号"><el-input v-model="subDialog.form.planNo" disabled /></el-form-item>
        <el-form-item label="客户标识">
          <el-input v-model="subDialog.form.customerRef" placeholder="如 CUST-0001" />
          <span class="muted">标识里带 FAIL 的会构造扣款失败，用来验证重试与暂停</span>
        </el-form-item>
        <el-form-item label="扣款方式">
          <el-select v-model="subDialog.form.payMethod" style="width: 160px">
            <el-option label="银行卡" value="CARD" />
            <el-option label="账户" value="ACCOUNT" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="subDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="subDialog.submitting" @click="submitSubscribe">签约</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.card-head .query-row {
  display: flex;
  gap: 8px;
  align-items: center;
}
</style>