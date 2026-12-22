<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import feeApi from '@/api/fee'
import { hasPerm } from '@/lib/auth'
import { money, amount, time, statusType, statusText } from '@/lib/format'

const tab = ref('rules')
const loading = ref(false)

// ---------------------------------------------------------------- 规则
const rules = ref([])
const tiers = ref([])
const ruleDialog = reactive({ open: false, form: blankRule(), tiers: [] })

function blankRule() {
  return {
    ruleNo: '', ruleName: '', scope: 'GLOBAL', scopeRef: '', feeType: 'MARKUP',
    payer: 'MERCHANT', calcMode: 'PERCENT', baseField: 'AMOUNT', currency: 'USD',
    priority: 100, status: 'ENABLED', effectiveFrom: '', effectiveTo: '',
    tiers: [{ tierNo: 1, fromMinor: 0, toMinor: null, rateBps: 60, fixedFeeMinor: 0 }]
  }
}

const FEE_TYPES = [
  { v: 'INTERCHANGE', t: '卡组织交换费' }, { v: 'ASSESSMENT', t: '卡组织评估费' },
  { v: 'MARKUP', t: '收单加价' }, { v: 'FX_MARKUP', t: '换汇加点' },
  { v: 'CROSS_BORDER', t: '跨境处理费' }, { v: 'CHARGEBACK', t: '拒付处理费' },
  { v: 'PAYOUT', t: '出款手续费' }, { v: 'SERVICE', t: '服务费' }
]
const feeTypeText = v => FEE_TYPES.find(x => x.v === v)?.t || v || '-'

function editRule(row) {
  ruleDialog.form = {
    ruleNo: row.ruleNo, ruleName: row.ruleName, scope: row.scope, scopeRef: row.scopeRef || '',
    feeType: row.feeType, payer: row.payer, calcMode: row.calcMode, baseField: row.baseField,
    currency: row.currency, priority: row.priority, status: row.status, tiers: [],
    effectiveFrom: row.effectiveFrom || '', effectiveTo: row.effectiveTo || ''
  }
  feeApi.tiers(row.ruleNo).then(rows => {
    ruleDialog.form.tiers = rows.length
      ? rows.map(t => ({ tierNo: t.tierNo, fromMinor: t.fromMinor, toMinor: t.toMinor, rateBps: t.rateBps, fixedFeeMinor: t.fixedFeeMinor }))
      : [{ tierNo: 1, fromMinor: 0, toMinor: null, rateBps: 0, fixedFeeMinor: 0 }]
    ruleDialog.open = true
  })
}

function newRule() {
  ruleDialog.form = blankRule()
  ruleDialog.open = true
}

function addTier() {
  const last = ruleDialog.form.tiers[ruleDialog.form.tiers.length - 1]
  ruleDialog.form.tiers.push({
    tierNo: ruleDialog.form.tiers.length + 1,
    fromMinor: last && last.toMinor ? Number(last.toMinor) + 1 : 0,
    toMinor: null, rateBps: 0, fixedFeeMinor: 0
  })
}

async function saveRule() {
  const payload = { ...ruleDialog.form }
  // 后端 LocalDateTime 只认 yyyy-MM-dd HH:mm:ss，空串会被当成非法时间，这里统一转成 null
  if (!payload.effectiveFrom) payload.effectiveFrom = null
  if (!payload.effectiveTo) payload.effectiveTo = null
  await feeApi.saveRule(payload)
  ElMessage.success('规则已保存')
  ruleDialog.open = false
  await loadRules()
}

async function toggleRule(row) {
  await feeApi.toggle(row.ruleNo)
  await loadRules()
}

async function loadRules() {
  loading.value = true
  try {
    rules.value = await feeApi.rules()
  } finally {
    loading.value = false
  }
}

async function showTiers(row) {
  tiers.value = await feeApi.tiers(row.ruleNo)
}

// ---------------------------------------------------------------- 试算
const quote = reactive({ merchantNo: '', channelCode: 'CH_US_CARD', paymentMethod: 'CARD', amountMinor: 10000, currency: 'USD' })
const quoteResult = ref(null)

async function runQuote() {
  quoteResult.value = await feeApi.quote({ ...quote, amountMinor: Number(quote.amountMinor) })
}

// ---------------------------------------------------------------- 明细
const details = reactive({ rows: [], total: 0, page: 1, size: 20, merchantNo: '', from: '', to: '', feeType: '' })

async function loadDetails() {
  const res = await feeApi.details({
    merchantNo: details.merchantNo || undefined, from: details.from || undefined,
    to: details.to || undefined, feeType: details.feeType || undefined,
    page: details.page, size: details.size
  })
  details.rows = res.records || []
  details.total = res.total || 0
}

// ---------------------------------------------------------------- 账单
const bills = ref([])
const billPage = reactive({ total: 0, page: 1, size: 20 })
const billForm = reactive({ merchantNo: '', from: '', to: '' })

async function loadBills() {
  const res = await feeApi.billsPage({
    merchantNo: billForm.merchantNo || undefined,
    pageNum: billPage.page,
    pageSize: billPage.size
  })
  bills.value = res.list || []
  billPage.total = Number(res.total || 0)
}

async function generateBill() {
  if (!billForm.merchantNo || !billForm.from || !billForm.to) {
    ElMessage.warning('商户号与账期都要填')
    return
  }
  await feeApi.generateBill(billForm.merchantNo, billForm.from, billForm.to)
  ElMessage.success('账单已生成')
  await loadBills()
}

onMounted(async () => {
  await loadRules()
  await loadDetails()
  await loadBills()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div><h2>计费中心</h2></div>
      <div class="toolbar">
        <el-button v-if="hasPerm('fee:rule')" type="primary" @click="newRule">新建规则</el-button>
      </div>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="计费规则" name="rules">
        <el-card shadow="never">
          <el-table :data="rules" size="small" stripe>
            <el-table-column label="规则" min-width="200">
              <template #default="{ row }">
                <div>{{ row.ruleName }}</div>
                <div class="hint">{{ row.ruleNo }}</div>
              </template>
            </el-table-column>
            <el-table-column label="费用类型" width="130">
              <template #default="{ row }">{{ feeTypeText(row.feeType) }}</template>
            </el-table-column>
            <el-table-column label="承担方" width="90">
              <template #default="{ row }">{{ row.payer === 'MERCHANT' ? '商户' : row.payer === 'PLATFORM' ? '平台' : '客户' }}</template>
            </el-table-column>
            <el-table-column label="范围" width="160">
              <template #default="{ row }">
                {{ row.scope === 'GLOBAL' ? '全局' : row.scope === 'CHANNEL' ? '通道' : row.scope === 'MERCHANT' ? '商户' : '产品' }}
                <span v-if="row.scopeRef" class="hint"> · {{ row.scopeRef }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="currency" label="币种" width="80" />
            <el-table-column prop="priority" label="优先级" width="80" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'ENABLED' ? 'success' : 'info'">
                  {{ row.status === 'ENABLED' ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="200" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="showTiers(row)">档位</el-button>
                <el-button v-if="hasPerm('fee:rule')" link type="primary" @click="editRule(row)">编辑</el-button>
                <el-button v-if="hasPerm('fee:rule')" link :type="row.status === 'ENABLED' ? 'warning' : 'success'" @click="toggleRule(row)">
                  {{ row.status === 'ENABLED' ? '停用' : '启用' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>

          <div v-if="tiers.length" class="mt-3">
            <h4>当前规则档位</h4>
            <el-table :data="tiers" size="small" border>
              <el-table-column prop="tierNo" label="档" width="60" />
              <el-table-column label="区间（分）" min-width="180">
                <template #default="{ row }">{{ row.fromMinor }} ~ {{ row.toMinor === null ? '∞' : row.toMinor }}</template>
              </el-table-column>
              <el-table-column label="费率" width="120">
                <template #default="{ row }">{{ row.rateBps === null ? '-' : row.rateBps + ' bps' }}</template>
              </el-table-column>
              <el-table-column label="固定费" width="120">
                <template #default="{ row }">{{ row.fixedFeeMinor === null ? '-' : row.fixedFeeMinor + ' 分' }}</template>
              </el-table-column>
            </el-table>
          </div>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="计费试算" name="quote">
        <el-card shadow="never">
          <el-form :inline="true" size="small">
            <el-form-item label="商户号"><el-input v-model="quote.merchantNo" placeholder="可空" style="width: 160px" /></el-form-item>
            <el-form-item label="通道"><el-input v-model="quote.channelCode" style="width: 160px" /></el-form-item>
            <el-form-item label="金额（分）"><el-input v-model="quote.amountMinor" style="width: 120px" /></el-form-item>
            <el-form-item label="币种"><el-input v-model="quote.currency" style="width: 90px" /></el-form-item>
            <el-form-item><el-button type="primary" @click="runQuote">试算</el-button></el-form-item>
          </el-form>

          <template v-if="quoteResult">
            <div class="summary">
              <div><span class="hint">商户费</span><strong>{{ money(quoteResult.merchantFeeMinor, quoteResult.currency) }}</strong></div>
              <div><span class="hint">平台成本</span><strong>{{ money(quoteResult.platformCostMinor, quoteResult.currency) }}</strong></div>
              <div><span class="hint">毛利</span><strong>{{ money(quoteResult.revenueMinor, quoteResult.currency) }}</strong></div>
              <div><span class="hint">综合费率</span><strong>{{ quoteResult.effectiveRateBps }} bps</strong></div>
            </div>
            <el-table :data="quoteResult.components" size="small" border>
              <el-table-column label="费用项" width="150">
                <template #default="{ row }">{{ feeTypeText(row.feeType) }}</template>
              </el-table-column>
              <el-table-column label="承担方" width="90">
                <template #default="{ row }">{{ row.payer === 'MERCHANT' ? '商户' : '平台' }}</template>
              </el-table-column>
              <el-table-column prop="ruleNo" label="命中规则" min-width="180" />
              <el-table-column label="费率" width="100">
                <template #default="{ row }">{{ row.rateBps }} bps</template>
              </el-table-column>
              <el-table-column label="固定费" width="100">
                <template #default="{ row }">{{ row.fixedMinor }} 分</template>
              </el-table-column>
              <el-table-column label="金额" width="130">
                <template #default="{ row }">{{ amount(row.feeMinor, quote.currency) }}</template>
              </el-table-column>
            </el-table>
          </template>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="费用明细" name="details">
        <el-card shadow="never">
          <el-form :inline="true" size="small">
            <el-form-item label="商户号"><el-input v-model="details.merchantNo" style="width: 150px" /></el-form-item>
            <el-form-item label="起"><el-date-picker v-model="details.from" value-format="YYYY-MM-DD" style="width: 140px" /></el-form-item>
            <el-form-item label="止"><el-date-picker v-model="details.to" value-format="YYYY-MM-DD" style="width: 140px" /></el-form-item>
            <el-form-item label="费用项">
              <el-select v-model="details.feeType" clearable style="width: 150px">
                <el-option v-for="f in FEE_TYPES" :key="f.v" :label="f.t" :value="f.v" />
              </el-select>
            </el-form-item>
            <el-form-item><el-button type="primary" @click="loadDetails">查询</el-button></el-form-item>
          </el-form>

          <el-table :data="details.rows" size="small" stripe>
            <el-table-column label="计费日" width="110">
              <template #default="{ row }">{{ row.chargeDate }}</template>
            </el-table-column>
            <el-table-column prop="merchantNo" label="商户号" min-width="130" />
            <el-table-column label="费用项" width="130">
              <template #default="{ row }">{{ feeTypeText(row.feeType) }}</template>
            </el-table-column>
            <el-table-column label="承担方" width="80">
              <template #default="{ row }">{{ row.payer === 'MERCHANT' ? '商户' : '平台' }}</template>
            </el-table-column>
            <el-table-column label="费率" width="90">
              <template #default="{ row }">{{ row.rateBps ?? '-' }} bps</template>
            </el-table-column>
            <el-table-column label="费用" width="130">
              <template #default="{ row }">{{ money(row.feeMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column prop="refNo" label="业务单号" min-width="180" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }"><el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag></template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              :current-page="details.page"
              :page-size="details.size"
              :total="details.total"
              @current-change="p => { details.page = p; loadDetails() }"
              :sizes="[]"
            />
          </div>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="商户账单" name="bills">
        <el-card shadow="never">
          <el-form :inline="true" size="small">
            <el-form-item label="商户号"><el-input v-model="billForm.merchantNo" style="width: 150px" /></el-form-item>
            <el-form-item label="账期"><el-date-picker v-model="billForm.from" value-format="YYYY-MM-DD" style="width: 140px" /></el-form-item>
            <el-form-item label="至"><el-date-picker v-model="billForm.to" value-format="YYYY-MM-DD" style="width: 140px" /></el-form-item>
            <el-form-item>
              <el-button type="primary" @click="loadBills">查询</el-button>
              <el-button v-if="hasPerm('fee:bill')" @click="generateBill">生成账单</el-button>
            </el-form-item>
          </el-form>

          <el-table :data="bills" size="small" stripe>
            <el-table-column prop="billNo" label="账单号" min-width="170" />
            <el-table-column prop="merchantNo" label="商户号" min-width="130" />
            <el-table-column label="账期" width="200">
              <template #default="{ row }">{{ row.periodStart }} ~ {{ row.periodEnd }}</template>
            </el-table-column>
            <el-table-column label="笔数" width="70" prop="bizCount" />
            <el-table-column label="交易额" width="120">
              <template #default="{ row }">{{ amount(row.grossMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column label="退款" width="110">
              <template #default="{ row }">{{ amount(row.refundMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column label="费用" width="110">
              <template #default="{ row }">{{ amount(row.feeMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column label="净额" width="130">
              <template #default="{ row }"><strong>{{ money(row.netMinor, row.currency) }}</strong></template>
            </el-table-column>
            <el-table-column label="生成时间" width="160">
              <template #default="{ row }">{{ time(row.createdAt) }}</template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              :current-page="billPage.page"
              :page-size="billPage.size"
              :total="billPage.total"
              @current-change="p => { billPage.page = p; loadBills() }"
              @size-change="s => { billPage.size = s; billPage.page = 1; loadBills() }"
            />
          </div>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="ruleDialog.open" :title="ruleDialog.form.ruleNo ? '编辑计费规则' : '新建计费规则'" width="720px">
      <el-form label-width="96px" size="small">
        <el-form-item label="规则名称"><el-input v-model="ruleDialog.form.ruleName" /></el-form-item>
        <el-form-item label="费用类型">
          <el-select v-model="ruleDialog.form.feeType" style="width: 200px">
            <el-option v-for="f in FEE_TYPES" :key="f.v" :label="f.t" :value="f.v" />
          </el-select>
        </el-form-item>
        <el-form-item label="范围">
          <el-select v-model="ruleDialog.form.scope" style="width: 140px">
            <el-option label="全局" value="GLOBAL" />
            <el-option label="通道" value="CHANNEL" />
            <el-option label="商户" value="MERCHANT" />
            <el-option label="产品" value="PRODUCT" />
          </el-select>
          <el-input v-if="ruleDialog.form.scope !== 'GLOBAL'" v-model="ruleDialog.form.scopeRef"
                    placeholder="通道编码 / 商户号" style="width: 220px; margin-left: 8px" />
        </el-form-item>
        <el-form-item label="承担方">
          <el-radio-group v-model="ruleDialog.form.payer">
            <el-radio-button label="MERCHANT">商户</el-radio-button>
            <el-radio-button label="PLATFORM">平台</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="计费方式">
          <el-select v-model="ruleDialog.form.calcMode" style="width: 140px">
            <el-option label="比例" value="PERCENT" />
            <el-option label="固定" value="FIXED" />
            <el-option label="阶梯" value="TIER" />
          </el-select>
        </el-form-item>
        <el-form-item label="币种 / 优先级">
          <el-input v-model="ruleDialog.form.currency" style="width: 100px" />
          <el-input-number v-model="ruleDialog.form.priority" :min="1" :max="999" style="margin-left: 8px" />
        </el-form-item>
        <el-form-item label="生效时间">
          <el-date-picker v-model="ruleDialog.form.effectiveFrom" type="datetime" value-format="YYYY-MM-DD HH:mm:ss"
                          placeholder="空=立即生效" style="width: 200px" />
          <span class="hint" style="margin: 0 8px">至</span>
          <el-date-picker v-model="ruleDialog.form.effectiveTo" type="datetime" value-format="YYYY-MM-DD HH:mm:ss"
                          placeholder="空=长期有效" style="width: 200px" />
        </el-form-item>

        <el-form-item label="阶梯档位">
          <div style="width: 100%">
            <div v-for="(t, i) in ruleDialog.form.tiers" :key="i" class="tier-row">
              <el-input-number v-model="t.fromMinor" :min="0" placeholder="起（分）" controls-position="right" />
              <el-input-number v-model="t.toMinor" :min="0" placeholder="止（分，空=不封顶）" controls-position="right" />
              <el-input-number v-model="t.rateBps" :min="0" placeholder="费率 bps" controls-position="right" />
              <el-input-number v-model="t.fixedFeeMinor" :min="0" placeholder="固定费（分）" controls-position="right" />
              <el-button link type="danger" @click="ruleDialog.form.tiers.splice(i, 1)">删除</el-button>
            </div>
            <el-button link type="primary" @click="addTier">+ 增加档位</el-button>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruleDialog.open = false">取消</el-button>
        <el-button type="primary" @click="saveRule">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.summary { display: flex; gap: 32px; margin: 12px 0 16px; }
.summary .hint { display: block; font-size: 12px; }
.summary strong { font-size: 20px; }
.tier-row { display: flex; gap: 8px; align-items: center; margin-bottom: 8px; }
</style>