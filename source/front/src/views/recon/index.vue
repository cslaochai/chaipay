<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessageBox, ElMessage } from 'element-plus'
import api from '@/api'
import DetailDialog from '@/components/DetailDialog.vue'
import { amount, statusText, statusType, time, channelName, currencyText, currencyFull } from '@/lib/format'

const route = useRoute()
/** 差错单与全部记录都走服务端分页，total 为库里真实条数 */
const excRows = ref([])
const excPage = ref(1)
const excSize = ref(20)
const excTotal = ref(0)
const recRows = ref([])
const recPage = ref(1)
const recSize = ref(20)
const recTotal = ref(0)
const summary = ref(null)
const loading = ref(false)
const running = ref(false)
const tab = ref('exception')
const intentFilter = ref('')

const bankFiles = ref([])
const bankLoading = ref(false)
const bankDate = ref(new Date().toLocaleDateString('sv-SE'))
const activeBankFile = ref(null)
const bankLines = ref([])
const bankDiffs = ref([])

const codes = ref([])
const codeScope = ref('')
const tester = reactive({ source: 'CHAIBANK', sourceCode: '51', result: null })

const detail = reactive({ open: false, title: '详情', subject: '', subtitle: '', status: null, fields: [] })

function showException(row) {
  detail.title = '对账差异详情'
  detail.subject = row.intentNo || row.reconId
  detail.subtitle = `${channelName(row.channelCode)} · ${currencyFull(row.currency)}`
  detail.status = { text: statusText(row.status), type: statusType(row.status) }
  detail.fields = [
    { label: '差异类型', value: statusText(row.status) },
    { label: '渠道', value: channelName(row.channelCode) },
    { label: '币种', value: currencyFull(row.currency) },
    { label: '交易单号', value: row.intentNo, mono: true },
    { label: '内部金额', value: amount(row.internalAmountMinor, row.currency), mono: true },
    { label: '渠道金额', value: amount(row.channelAmountMinor, row.currency), mono: true },
    { label: '差额', value: amount(row.diffMinor, row.currency), mono: true, strong: true },
    { label: '备注', value: row.remark }
  ]
  detail.open = true
}

function showRecord(row) {
  detail.title = '对账记录详情'
  detail.subject = row.reconId
  detail.subtitle = `${row.reconDate} · ${channelName(row.channelCode)}`
  detail.status = { text: statusText(row.status), type: statusType(row.status) }
  detail.fields = [
    { label: '对账ID', value: row.reconId, mono: true },
    { label: '对账日', value: row.reconDate },
    { label: '渠道', value: channelName(row.channelCode) },
    { label: '渠道流水号', value: row.channelRef, mono: true },
    { label: '内部金额', value: amount(row.internalAmountMinor, row.currency), mono: true },
    { label: '渠道金额', value: amount(row.channelAmountMinor, row.currency), mono: true },
    { label: '币种', value: currencyFull(row.currency) },
    { label: '状态', value: statusText(row.status) },
    { label: '生成时间', value: time(row.createdAt) }
  ]
  detail.open = true
}

async function load() {
  loading.value = true
  try {
    const keyword = intentFilter.value.trim() || undefined
    const [exc, rec] = await Promise.all([
      api.reconExceptionPage({ keyword, pageNum: excPage.value, pageSize: excSize.value }),
      api.reconPage({ keyword, pageNum: recPage.value, pageSize: recSize.value })
    ])
    excRows.value = exc.list || []
    excTotal.value = Number(exc.total || 0)
    recRows.value = rec.list || []
    recTotal.value = Number(rec.total || 0)
  } finally {
    loading.value = false
  }
}

/** 组内翻页：差错单 */
function changeExcPage(p) {
  excPage.value = p
  load()
}

function changeExcSize(s) {
  excSize.value = s
  excPage.value = 1
  load()
}

/** 组内翻页：全部记录 */
function changeRecPage(p) {
  recPage.value = p
  load()
}

function changeRecSize(s) {
  recSize.value = s
  recPage.value = 1
  load()
}

function clearFilter() {
  intentFilter.value = ''
  excPage.value = 1
  recPage.value = 1
  load()
}

function search() {
  excPage.value = 1
  recPage.value = 1
  load()
}

async function run() {
  running.value = true
  try {
    summary.value = await api.runRecon()
    excPage.value = 1
    recPage.value = 1
    await load()
    ElMessage.success('对账完成')
  } finally {
    running.value = false
  }
}

async function resolve(row) {
  const { value } = await ElMessageBox.prompt('填写核实结论', '处理对账差异', {
    confirmButtonText: '标记已处理',
    cancelButtonText: '取消',
    inputPlaceholder: '例如：渠道回单已核对，确认为渠道侧延迟入账'
  })
  await api.resolveRecon(row.reconId, value || '人工核实')
  await load()
}

onMounted(() => {
  if (route.query.intentNo) intentFilter.value = String(route.query.intentNo)
  load()
  loadBankFiles()
  loadCodes()
})

/** 差错码字典。 */
async function loadCodes() {
  codes.value = await api.reasonCodes(codeScope.value || undefined)
}

/** 试翻译一条来源码。 */
async function translateCode() {
  if (!tester.source || !tester.sourceCode) return
  tester.result = await api.translateReason(tester.source, tester.sourceCode)
}

/** 银行对账：已拉取的文件列表。 */
async function loadBankFiles() {
  bankFiles.value = await api.bankReconFiles()
}

/** 拉取银行日终文件并自动勾对。 */
async function fetchBank() {
  bankLoading.value = true
  try {
    const files = await api.bankReconFetch(bankDate.value)
    await loadBankFiles()
    if (files && files.length) {
      await openBankFile(files[0])
    }
    ElMessage.success(`已拉取 ${files ? files.length : 0} 家法人的对账文件`)
  } finally {
    bankLoading.value = false
  }
}

/** 打开某份银行文件：明细 + 差异。 */
async function openBankFile(row) {
  activeBankFile.value = row
  bankLines.value = await api.bankReconLines(row.fileNo)
  bankDiffs.value = await api.bankReconDiffs(row.fileNo)
}

/** 处置一条银行差异。 */
async function resolveBankDiff(row) {
  const { value } = await ElMessageBox.prompt('填写核实结论', '处置银行差异', {
    confirmButtonText: '标记已处理',
    cancelButtonText: '取消',
    inputPlaceholder: '例如：银行侧手续费另扣，已确认金额口径'
  })
  await api.resolveBankReconDiff(row.id, value || '人工核实')
  bankDiffs.value = await api.bankReconDiffs(activeBankFile.value.fileNo)
  await loadBankFiles()
}

const MATCH_TEXT = {
  MATCHED: '已勾对',
  AMOUNT_DIFF: '金额不符',
  BANK_ONLY: '银行多出',
  IGNORED: '不参与',
  UNMATCHED: '未匹配'
}
const MATCH_TYPE = { MATCHED: 'success', AMOUNT_DIFF: 'danger', BANK_ONLY: 'warning', IGNORED: 'info', UNMATCHED: 'info' }
const DIFF_TEXT = { BANK_ONLY: '银行有平台无', PLATFORM_ONLY: '平台有银行无', AMOUNT_DIFF: '金额不符' }
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>对账</h2>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="交易单号">
            <el-input v-model="intentFilter" clearable style="width: 240px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="search">查询</el-button>
            <el-button @click="clearFilter">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="query-actions">
          <el-button v-perm="'recon:run'" type="primary" :loading="running" @click="run">跑一次对账</el-button>
        </div>
      </div>
    </el-card>

    <div v-if="summary" class="summary">
      <div class="s-item"><div class="lbl">内部笔数</div><div class="val">{{ summary.internalCount }}</div></div>
      <div class="s-item ok"><div class="lbl">匹配</div><div class="val">{{ summary.matched }}</div></div>
      <div class="s-item bad"><div class="lbl">金额不符</div><div class="val">{{ summary.amountMismatch }}</div></div>
      <div class="s-item warn"><div class="lbl">渠道缺单（短款）</div><div class="val">{{ summary.missingInChannel }}</div></div>
      <div class="s-item warn"><div class="lbl">内部缺单（长款）</div><div class="val">{{ summary.missingInternal }}</div></div>
    </div>

    <el-card class="table-card tabs-card" shadow="never">
      <el-tabs v-model="tab">
        <el-tab-pane :label="`待处理差异（${excTotal}）`" name="exception">
          <el-table :data="excRows" size="small" stripe>
            <el-table-column prop="status" label="差异类型" width="140">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="渠道" width="150">
              <template #default="{ row }">{{ channelName(row.channelCode) }}</template>
            </el-table-column>
            <el-table-column label="币种" width="90">
              <template #default="{ row }">
                <el-tooltip :content="row.currency" placement="top">
                  <span>{{ currencyText(row.currency) }}</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column class-name="font-mono" label="交易单号" min-width="200">
              <template #default="{ row }">
                <span>{{ row.intentNo }}</span>
              </template>
            </el-table-column>
            <el-table-column label="内部金额" width="130" align="right">
              <template #default="{ row }"><span class="num">{{ amount(row.internalAmountMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="渠道金额" width="130" align="right">
              <template #default="{ row }"><span class="num">{{ amount(row.channelAmountMinor, row.currency) }}</span></template>
            </el-table-column>
            <el-table-column label="差额" width="120" align="right">
              <template #default="{ row }">
                <span class="num" :class="row.diffMinor === 0 ? '' : 'diff'">{{ amount(row.diffMinor, row.currency) }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
            <el-table-column label="操作" width="140">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="showException(row)">详情</el-button>
                <el-button v-perm="'recon:resolve'" link type="primary" size="small" @click="resolve(row)">核实</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              :current-page="excPage"
              :page-size="excSize"
              :total="excTotal"
              @current-change="changeExcPage"
              @size-change="changeExcSize"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane :label="`全部记录（${recTotal}）`" name="all">
          <el-table v-loading="loading" :data="recRows" size="small" stripe>
            <el-table-column class-name="font-mono" prop="reconId" label="对账ID" min-width="190" />
            <el-table-column prop="reconDate" label="对账日" width="110" />
            <el-table-column label="渠道" width="150">
              <template #default="{ row }">{{ channelName(row.channelCode) }}</template>
            </el-table-column>
            <el-table-column label="渠道流水号" min-width="160">
              <template #default="{ row }">
                <el-tooltip :content="row.channelRef" placement="top">
                  <span class="font-mono">{{ row.channelRef }}</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column label="内部/渠道" width="200" align="right">
              <template #default="{ row }">
                <span class="num">{{ amount(row.internalAmountMinor, row.currency) }} / {{ amount(row.channelAmountMinor, row.currency) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="130">
              <template #default="{ row }">
                <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="生成时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="80">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="showRecord(row)">详情</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="list-footer">
            <ListPager
              :current-page="recPage"
              :page-size="recSize"
              :total="recTotal"
              @current-change="changeRecPage"
              @size-change="changeRecSize"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane :label="`银行日终文件（${bankFiles.length}）`" name="bank">
          <div class="bank-bar">
            <el-date-picker v-model="bankDate" type="date" value-format="YYYY-MM-DD" size="small" style="width: 150px" />
            <el-button v-perm="'settlement:run'" size="small" type="primary" :loading="bankLoading" @click="fetchBank">
              拉取并对账
            </el-button>
            <span class="muted">从 ChaiBank 拉 HDR/DTL/TRL 文件，先核头尾与校验值，再按业务单号逐笔勾对</span>
          </div>

          <el-table v-loading="bankLoading" :data="bankFiles" size="small" stripe>
            <el-table-column class-name="font-mono" prop="fileNo" label="文件号" min-width="210" />
            <el-table-column prop="orgNo" label="法人" width="90" />
            <el-table-column prop="bizDate" label="业务日" width="110" />
            <el-table-column prop="lineCount" label="明细笔数" width="90" align="right" />
            <el-table-column label="已勾对" width="90" align="right">
              <template #default="{ row }"><span class="num">{{ row.matchedCount }}</span></template>
            </el-table-column>
            <el-table-column label="差异" width="90" align="right">
              <template #default="{ row }">
                <span class="num" :class="row.diffCount ? 'diff' : ''">{{ row.diffCount }}</span>
              </template>
            </el-table-column>
            <el-table-column label="校验" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.checksumOk ? 'success' : 'danger'">{{ row.checksumOk ? '通过' : '失败' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="100" />
            <el-table-column label="拉取时间" width="160">
              <template #default="{ row }"><span class="muted">{{ time(row.fetchTime) }}</span></template>
            </el-table-column>
            <el-table-column fixed="right" label="操作" width="90">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openBankFile(row)">明细</el-button>
              </template>
            </el-table-column>
          </el-table>

          <template v-if="activeBankFile">
            <div class="bank-section">
              <span>文件明细</span>
              <span class="muted">{{ activeBankFile.fileName }} · 收 {{ amount(activeBankFile.creditMinor, 'CNY') }} / 支 {{ amount(activeBankFile.debitMinor, 'CNY') }}</span>
            </div>
            <el-table :data="bankLines" size="small" stripe max-height="360">
              <el-table-column prop="seq" label="#" width="60" />
              <el-table-column class-name="font-mono" prop="txnNo" label="银行流水号" min-width="200" />
              <el-table-column label="发生时间" width="160">
                <template #default="{ row }"><span class="muted">{{ time(row.occurredAt) }}</span></template>
              </el-table-column>
              <el-table-column label="方向" width="70">
                <template #default="{ row }">{{ row.direction === 'C' ? '收' : '支' }}</template>
              </el-table-column>
              <el-table-column label="金额" width="130" align="right">
                <template #default="{ row }"><span class="num">{{ amount(row.amountMinor, row.currency) }}</span></template>
              </el-table-column>
              <el-table-column prop="bizType" label="业务类型" width="140" />
              <el-table-column class-name="font-mono" prop="refNo" label="业务单号" min-width="200" />
              <el-table-column label="勾对" width="100">
                <template #default="{ row }">
                  <el-tag size="small" :type="MATCH_TYPE[row.matchStatus] || 'info'">{{ MATCH_TEXT[row.matchStatus] || row.matchStatus }}</el-tag>
                </template>
              </el-table-column>
            </el-table>

            <div class="bank-section">
              <span>差异（{{ bankDiffs.length }}）</span>
            </div>
            <el-table :data="bankDiffs" size="small" stripe>
              <el-table-column class-name="font-mono" prop="refNo" label="业务单号" min-width="200" />
              <el-table-column label="类型" width="130">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.diffType === 'AMOUNT_DIFF' ? 'danger' : 'warning'">{{ DIFF_TEXT[row.diffType] || row.diffType }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="银行金额" width="130" align="right">
                <template #default="{ row }"><span class="num">{{ amount(row.bankAmountMinor, 'CNY') }}</span></template>
              </el-table-column>
              <el-table-column label="平台金额" width="130" align="right">
                <template #default="{ row }"><span class="num">{{ amount(row.internalAmountMinor, 'CNY') }}</span></template>
              </el-table-column>
              <el-table-column label="差额" width="120" align="right">
                <template #default="{ row }"><span class="num diff">{{ amount(row.diffMinor, 'CNY') }}</span></template>
              </el-table-column>
              <el-table-column prop="remark" label="说明" min-width="200" show-overflow-tooltip />
              <el-table-column label="状态" width="90">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.status === 'OPEN' ? 'warning' : 'success'">{{ row.status === 'OPEN' ? '待处理' : '已处理' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column fixed="right" label="操作" width="90">
                <template #default="{ row }">
                  <el-button v-if="row.status === 'OPEN'" v-perm="'settlement:run'" link type="primary" size="small" @click="resolveBankDiff(row)">处置</el-button>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </el-tab-pane>

        <el-tab-pane :label="`差错码字典（${codes.length}）`" name="codes">
          <div class="bank-bar">
            <el-select v-model="codeScope" clearable placeholder="全部码域" style="width: 140px" @change="loadCodes">
              <el-option label="授权 AUTH" value="AUTH" />
              <el-option label="出款 PAYOUT" value="PAYOUT" />
              <el-option label="拒付 CHARGEBACK" value="CHARGEBACK" />
              <el-option label="渠道 CHANNEL" value="CHANNEL" />
            </el-select>
            <span class="muted">试翻译</span>
            <el-input v-model="tester.source" style="width: 130px" placeholder="来源" />
            <el-input v-model="tester.sourceCode" style="width: 110px" placeholder="原始码" @keyup.enter="translateCode" />
            <el-button size="small" type="primary" @click="translateCode">翻译</el-button>
            <span v-if="tester.result" class="muted">
              → <strong>{{ tester.result.platformCode }}</strong> {{ tester.result.title }}（{{ tester.result.advice }}）
            </span>
          </div>

          <el-table :data="codes" size="small" stripe>
            <el-table-column class-name="font-mono" prop="platformCode" label="平台码" min-width="170">
              <template #default="{ row }"><span class="font-mono">{{ row.code }}</span></template>
            </el-table-column>
            <el-table-column prop="scope" label="码域" width="110" />
            <el-table-column prop="source" label="来源" width="120" />
            <el-table-column class-name="font-mono" prop="sourceCode" label="原始码" width="100" />
            <el-table-column prop="title" label="中文含义" min-width="150" />
            <el-table-column prop="advice" label="处置建议" min-width="240" show-overflow-tooltip />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <DetailDialog
      v-model="detail.open"
      :title="detail.title"
      :subject="detail.subject"
      :subtitle="detail.subtitle"
      :status="detail.status"
      :fields="detail.fields"
      width="600px"
    />
  </div>
</template>

<style scoped>
:deep(.el-table .cell) {
  white-space: normal;
  word-break: break-all;
}

.summary {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
  margin-bottom: 16px;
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
  font-size: 22px;
  font-weight: 700;
  font-family: 'SF Mono', Consolas, monospace;
  margin-top: 4px;
}

.s-item.ok .val {
  color: var(--ok);
}

.s-item.bad .val {
  color: var(--bad);
}

.s-item.warn .val {
  color: var(--warn);
}

.diff {
  color: var(--bad);
}

.bank-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.bank-section {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin: 18px 0 8px;
  font-size: 13px;
  font-weight: 600;
}
</style>

