<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import apmApi from '@/api/apm'
import { hasPerm } from '@/lib/auth'
import { money, amount, time, countryText, currencyText } from '@/lib/format'

const tab = ref('methods')
const canOperate = hasPerm('apm:operate')

// ---------------------------------------------------------------- 方式与提供方
const providers = ref([])
const methods = ref([])
const providerDialog = reactive({ open: false, form: { providerCode: '', providerName: '', countryCode: 'BR', providerType: 'SCHEME' } })
const methodDialog = reactive({ open: false, form: { methodCode: '', providerCode: 'APP_PIX_BR', methodName: '', methodType: 'A2A', currency: 'BRL' } })

const METHOD_TYPE = { WALLET: '钱包', A2A: '账户直连', DIRECT_DEBIT: '直接借记', CASH: '现金', BNPL: '先买后付' }

async function loadBase() {
  providers.value = await apmApi.providers()
  methods.value = await apmApi.methods()
}

async function saveProvider() {
  await apmApi.saveProvider(providerDialog.form)
  ElMessage.success('提供方已保存')
  providerDialog.open = false
  await loadBase()
}

async function saveMethod() {
  await apmApi.saveMethod(methodDialog.form)
  ElMessage.success('支付方式已保存')
  methodDialog.open = false
  await loadBase()
}

// ---------------------------------------------------------------- PIX
const charges = ref([])
const pixForm = reactive({ amountMinor: 10000 })

async function loadCharges() {
  charges.value = await apmApi.pixCharges()
}

async function createPix() {
  const charge = await apmApi.createPix(Number(pixForm.amountMinor))
  ElMessage.success('PIX 收款单已生成，txid ' + charge.txid)
  await loadCharges()
}

async function payPix(row) {
  await apmApi.payPix(row.chargeNo)
  await loadCharges()
}

async function refundPix(row) {
  await apmApi.refundPix(row.chargeNo)
  await loadCharges()
}

const PIX_STATUS = { ACTIVE: ['待付款', 'warning'], PAID: ['已付款', 'success'], EXPIRED: ['已过期', 'info'], REFUNDED: ['已退款', 'info'] }

// ---------------------------------------------------------------- SEPA
const mandates = ref([])
const mandateForm = reactive({ merchantNo: '', iban: 'DE89370400440532013000', umr: '' })

async function loadMandates() {
  mandates.value = await apmApi.mandates(mandateForm.merchantNo || undefined)
}

async function createMandate() {
  if (!mandateForm.merchantNo) {
    ElMessage.warning('先填商户号')
    return
  }
  await apmApi.createMandate({ ...mandateForm })
  ElMessage.success('授权已登记，IBAN 已脱敏')
  await loadMandates()
}

async function cancelMandate(row) {
  await apmApi.cancelMandate(row.mandateNo)
  await loadMandates()
}

onMounted(async () => {
  await loadBase()
  await loadCharges()
  await loadMandates()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div><h2>本地支付方式</h2></div>
      <div class="toolbar"><el-button @click="loadBase(); loadCharges(); loadMandates()">刷新</el-button></div>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="支付方式" name="methods">
        <el-card shadow="never">
          <div class="card-head">
                        <div>
              <el-button v-if="canOperate" size="small" @click="providerDialog.open = true">新增提供方</el-button>
              <el-button v-if="canOperate" size="small" type="primary" @click="methodDialog.open = true">新增方式</el-button>
            </div>
          </div>

          <el-table :data="methods" size="small" stripe>
            <el-table-column prop="methodCode" label="方式" width="130" />
            <el-table-column prop="methodName" label="名称" min-width="170" />
            <el-table-column label="类型" width="110">
              <template #default="{ row }">{{ METHOD_TYPE[row.methodType] || row.methodType }}</template>
            </el-table-column>
            <el-table-column prop="providerCode" label="提供方" min-width="170" />
            <el-table-column label="币种" width="110">
              <template #default="{ row }">{{ currencyText(row.currency) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'ACTIVE' ? 'success' : 'info'">
                  {{ row.status === 'ACTIVE' ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>

          <h4 class="mt-3">接入方</h4>
          <el-table :data="providers" size="small" border>
            <el-table-column prop="providerCode" label="编码" width="170" />
            <el-table-column prop="providerName" label="名称" min-width="200" />
            <el-table-column label="国家" width="110">
              <template #default="{ row }">{{ countryText(row.countryCode) }}</template>
            </el-table-column>
            <el-table-column prop="providerType" label="类型" width="110" />
          </el-table>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="PIX 收款（巴西）" name="pix">
        <el-card shadow="never">
          <el-form :inline="true" size="small">
            <el-form-item label="金额（分）"><el-input v-model="pixForm.amountMinor" style="width: 140px" /></el-form-item>
            <el-form-item>
              <el-button v-if="canOperate" type="primary" @click="createPix">生成收款码</el-button>
            </el-form-item>
                      </el-form>

          <el-table :data="charges" size="small" stripe>
            <el-table-column prop="chargeNo" label="收款单号" min-width="170" />
            <el-table-column prop="txid" label="txid" min-width="200" />
            <el-table-column label="金额" width="130">
              <template #default="{ row }">{{ money(row.amountMinor, 'BRL') }}</template>
            </el-table-column>
            <el-table-column label="过期时间" width="170">
              <template #default="{ row }">{{ time(row.expireAt) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="(PIX_STATUS[row.status] || ['', 'info'])[1]">
                  {{ (PIX_STATUS[row.status] || [row.status])[0] }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="170">
              <template #default="{ row }">
                <template v-if="canOperate">
                  <el-button v-if="row.status === 'ACTIVE'" link type="success" @click="payPix(row)">模拟付款</el-button>
                  <el-button v-if="row.status === 'PAID'" link type="warning" @click="refundPix(row)">退款</el-button>
                </template>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="SEPA 授权（欧洲）" name="sepa">
        <el-card shadow="never">
          <el-form :inline="true" size="small">
            <el-form-item label="商户号"><el-input v-model="mandateForm.merchantNo" style="width: 160px" /></el-form-item>
            <el-form-item label="IBAN"><el-input v-model="mandateForm.iban" style="width: 260px" /></el-form-item>
            <el-form-item label="UMR"><el-input v-model="mandateForm.umr" placeholder="可空，默认 CHPY-商户号" style="width: 180px" /></el-form-item>
            <el-form-item>
              <el-button v-if="canOperate" type="primary" @click="createMandate">登记授权</el-button>
              <el-button @click="loadMandates">查询</el-button>
            </el-form-item>
          </el-form>

          <el-table :data="mandates" size="small" stripe>
            <el-table-column prop="mandateNo" label="授权号" min-width="170" />
            <el-table-column prop="merchantNo" label="商户号" min-width="140" />
            <el-table-column prop="debtorIbanMasked" label="IBAN（脱敏）" min-width="200" />
            <el-table-column prop="umr" label="UMR" min-width="160" />
            <el-table-column prop="signedAt" label="签署日" width="120" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'ACTIVE' ? 'success' : 'info'">
                  {{ row.status === 'ACTIVE' ? '生效' : '已撤销' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="110">
              <template #default="{ row }">
                <el-button v-if="canOperate && row.status === 'ACTIVE'" link type="danger" @click="cancelMandate(row)">撤销</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="providerDialog.open" title="新增提供方" width="460px">
      <el-form label-width="90px" size="small">
        <el-form-item label="编码"><el-input v-model="providerDialog.form.providerCode" placeholder="留空自动生成" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="providerDialog.form.providerName" /></el-form-item>
        <el-form-item label="国家"><el-input v-model="providerDialog.form.countryCode" placeholder="BR / DE / IN / JP" /></el-form-item>
        <el-form-item label="类型">
          <el-select v-model="providerDialog.form.providerType" style="width: 160px">
            <el-option label="清算网络" value="SCHEME" />
            <el-option label="银行" value="BANK" />
            <el-option label="钱包" value="WALLET" />
            <el-option label="收单机构" value="PSP" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="providerDialog.open = false">取消</el-button>
        <el-button type="primary" @click="saveProvider">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="methodDialog.open" title="新增支付方式" width="480px">
      <el-form label-width="90px" size="small">
        <el-form-item label="编码"><el-input v-model="methodDialog.form.methodCode" placeholder="留空自动生成" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="methodDialog.form.methodName" /></el-form-item>
        <el-form-item label="提供方">
          <el-select v-model="methodDialog.form.providerCode" style="width: 220px">
            <el-option v-for="p in providers" :key="p.providerCode" :label="p.providerName" :value="p.providerCode" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="methodDialog.form.methodType" style="width: 160px">
            <el-option label="账户直连" value="A2A" />
            <el-option label="直接借记" value="DIRECT_DEBIT" />
            <el-option label="现金" value="CASH" />
            <el-option label="钱包" value="WALLET" />
          </el-select>
        </el-form-item>
        <el-form-item label="币种"><el-input v-model="methodDialog.form.currency" style="width: 100px" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="methodDialog.open = false">取消</el-button>
        <el-button type="primary" @click="saveMethod">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>