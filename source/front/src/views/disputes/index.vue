<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import api from '@/api'
import DetailDialog from '@/components/DetailDialog.vue'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { amount, statusText, statusType, time, currencyText, currencyFull } from '@/lib/format'

const route = useRoute()
const list = ref([])
const loading = ref(false)
const intentFilter = ref('')
const { page, size, total, rows } = usePager(list)
const dialog = reactive({ open: false, intentNo: '', reasonCode: '4855', submitting: false })

const detail = reactive({ open: false, subject: '', subtitle: '', status: null, fields: [] })

function showDetail(row) {
  detail.subject = row.disputeNo
  detail.subtitle = `${row.intentNo} · ${row.merchantNo}`
  detail.status = { text: statusText(row.status), type: statusType(row.status) }
  detail.fields = [
    { label: '争议号', value: row.disputeNo, mono: true },
    { label: '交易单号', value: row.intentNo, mono: true },
    { label: '商户号', value: row.merchantNo },
    { label: '争议金额', value: amount(row.amountMinor, row.currency), mono: true, strong: true },
    { label: '币种', value: currencyFull(row.currency) },
    { label: '原因码', value: row.reasonCode },
    { label: '状态', value: statusText(row.status) },
    { label: '举证截止', value: time(row.evidenceDeadline) },
    { label: '备注', value: row.note }
  ]
  detail.open = true
}

const reasonCodes = [
  { code: '4855', label: '未收到商品' },
  { code: '4853', label: '商品与描述不符' },
  { code: '4863', label: '未授权交易 / 盗刷' },
  { code: '4870', label: '重复扣款' },
  { code: '4807', label: '商户未响应' }
]

async function load() {
  loading.value = true
  try {
    const data = await api.disputes()
    list.value = intentFilter.value ? data.filter(d => d.intentNo === intentFilter.value) : data
    page.value = 1
  } finally {
    loading.value = false
  }
}

function clearFilter() {
  intentFilter.value = ''
  load()
}

async function open() {
  dialog.submitting = true
  try {
    await api.openDispute(dialog.intentNo, dialog.reasonCode)
    dialog.open = false
    await load()
  } finally {
    dialog.submitting = false
  }
}

async function evidence(row) {
  const { value } = await ElMessageBox.prompt('举证材料说明', '提交举证', {
    confirmButtonText: '提交',
    cancelButtonText: '取消'
  })
  await api.submitEvidence(row.disputeNo, value || 'shipment proof')
  await load()
}

async function judge(row, won) {
  await api.resolveDispute(row.disputeNo, won)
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
        <h2>{{ route.meta?.title || '拒付' }}</h2>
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
          <el-button v-perm="'dispute:operate'" type="primary" @click="dialog.open = true">开案</el-button>
        </div>
      </div>
    </el-card>

    <el-card class="table-card" shadow="never">
      <div class="card-head">
        <h3>争议清单</h3>
        <span class="hint">共 {{ total }} 笔</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column class-name="font-mono" prop="disputeNo" label="争议号" min-width="200" />
        <el-table-column class-name="font-mono" prop="intentNo" label="交易单号" min-width="190" />
        <el-table-column prop="merchantNo" label="商户" width="130" />
        <el-table-column label="金额" width="150" align="right">
          <template #default="{ row }">
            <span class="num">{{ amount(row.amountMinor, row.currency) }}</span>
            <span class="muted">{{ currencyText(row.currency) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="reasonCode" label="原因码" width="90" />
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="举证截止" width="180">
          <template #default="{ row }"><span class="muted">{{ time(row.evidenceDeadline) }}</span></template>
        </el-table-column>
        <el-table-column prop="note" label="备注" min-width="160" show-overflow-tooltip />
        <el-table-column label="操作" width="260">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="showDetail(row)">详情</el-button>
            <el-button v-if="row.status === 'CHARGEBACK_OPENED'" v-perm="'dispute:operate'" link type="primary" size="small" @click="evidence(row)">举证</el-button>
            <template v-if="row.status === 'EVIDENCE_SUBMITTED'">
              <el-button v-perm="'dispute:arbitrate'" link type="success" size="small" @click="judge(row, true)">裁决胜</el-button>
              <el-button v-perm="'dispute:arbitrate'" link type="danger" size="small" @click="judge(row, false)">裁决败</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <div class="list-footer">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :page-sizes="PAGE_SIZES"
          :total="total"
          background
          layout="total, sizes, prev, pager, next, jumper"
        />
      </div>
    </el-card>

    <el-dialog v-model="dialog.open" title="开立拒付争议" width="480px">
      <el-form label-width="90px">
        <el-form-item label="支付单号">
          <el-input v-model="dialog.intentNo" placeholder="必须是一笔已请款的交易" />
        </el-form-item>
        <el-form-item label="原因码">
          <el-select v-model="dialog.reasonCode" style="width: 100%">
            <el-option v-for="r in reasonCodes" :key="r.code" :label="`${r.code} · ${r.label}`" :value="r.code" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.open = false">取消</el-button>
        <el-button type="primary" :loading="dialog.submitting" @click="open">开案</el-button>
      </template>
    </el-dialog>

    <DetailDialog
      v-model="detail.open"
      title="拒付详情"
      :subject="detail.subject"
      :subtitle="detail.subtitle"
      :status="detail.status"
      :fields="detail.fields"
      width="600px"
    />
  </div>
</template>

