<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessageBox, ElMessage } from 'element-plus'
import api from '@/api'
import DetailDialog from '@/components/DetailDialog.vue'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { amount, statusText, statusType, time, channelName, currencyText, currencyFull, intentTail } from '@/lib/format'

const route = useRoute()
const records = ref([])
const exceptions = ref([])
const summary = ref(null)
const loading = ref(false)
const running = ref(false)
const tab = ref('exception')
const intentFilter = ref('')

const { page: excPage, size: excSize, total: excTotal, rows: excRows } = usePager(exceptions)
const { page: recPage, size: recSize, total: recTotal, rows: recRows } = usePager(records)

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
    records.value = await api.recon()
    exceptions.value = await api.reconExceptions()
    if (intentFilter.value) {
      records.value = records.value.filter(r => r.intentNo === intentFilter.value)
      exceptions.value = exceptions.value.filter(r => r.intentNo === intentFilter.value)
    }
    excPage.value = 1
    recPage.value = 1
  } finally {
    loading.value = false
  }
}

function clearFilter() {
  intentFilter.value = ''
  load()
}

async function run() {
  running.value = true
  try {
    summary.value = await api.runRecon()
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
})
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
            <el-input v-model="intentFilter" clearable style="width: 240px" @keyup.enter="load" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="load">查询</el-button>
            <el-button @click="clearFilter">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="query-actions">
          <el-button :loading="loading" @click="load">刷新</el-button>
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
            <el-table-column class-name="font-mono" label="交易单号" min-width="150">
              <template #default="{ row }">
                <el-tooltip :content="row.intentNo" placement="top">
                  <span>{{ intentTail(row.intentNo) }}</span>
                </el-tooltip>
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
            <el-pagination
              v-model:current-page="excPage"
              v-model:page-size="excSize"
              :page-sizes="PAGE_SIZES"
              :total="excTotal"
              background
              layout="total, sizes, prev, pager, next, jumper"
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
            <el-pagination
              v-model:current-page="recPage"
              v-model:page-size="recSize"
              :page-sizes="PAGE_SIZES"
              :total="recTotal"
              background
              layout="total, sizes, prev, pager, next, jumper"
            />
          </div>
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
</style>

