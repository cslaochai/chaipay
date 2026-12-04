<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessageBox } from 'element-plus'
import api from '@/api'
import { amount, statusText, statusType, time } from '@/lib/format'

const list = ref([])
const loading = ref(false)
const dialog = reactive({ open: false, intentNo: '', reasonCode: '4855', submitting: false })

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
    list.value = await api.disputes()
  } finally {
    loading.value = false
  }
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

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>拒付</h2>
        <div class="sub">开案时先挂起商户待结算资金，裁决后按胜负做反向或冲回，拒付费单独计收入</div>
      </div>
      <div class="toolbar">
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button type="primary" @click="dialog.open = true">开案</el-button>
      </div>
    </div>

    <div class="panel">
      <el-table v-loading="loading" :data="list" size="small">
        <el-table-column prop="disputeNo" label="争议号" min-width="200" />
        <el-table-column prop="intentNo" label="intentNo" min-width="190" />
        <el-table-column prop="merchantNo" label="商户" width="130" />
        <el-table-column label="金额" width="150" align="right">
          <template #default="{ row }">
            <span class="num">{{ amount(row.amountMinor, row.currency) }} {{ row.currency }}</span>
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
        <el-table-column label="操作" width="200">
          <template #default="{ row }">
            <el-button v-if="row.status === 'CHARGEBACK_OPENED'" link type="primary" size="small" @click="evidence(row)">举证</el-button>
            <template v-if="row.status === 'EVIDENCE_SUBMITTED'">
              <el-button link type="success" size="small" @click="judge(row, true)">裁决胜</el-button>
              <el-button link type="danger" size="small" @click="judge(row, false)">裁决败</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!list.length" class="hint">还没有争议单</div>
    </div>

    <el-dialog v-model="dialog.open" title="开立拒付争议" width="480px">
      <el-form label-width="90px">
        <el-form-item label="intentNo">
          <el-input v-model="dialog.intentNo" placeholder="必须是一笔已请款的交易" />
        </el-form-item>
        <el-form-item label="原因码">
          <el-select v-model="dialog.reasonCode" style="width: 100%">
            <el-option v-for="r in reasonCodes" :key="r.code" :label="`${r.code} · ${r.label}`" :value="r.code" />
          </el-select>
        </el-form-item>
      </el-form>
      <div class="hint">
        开案会把金额从商户待结算转到应收挂账，同时记一笔拒付处理费；裁决胜诉才冲回本金。
      </div>
      <template #footer>
        <el-button @click="dialog.open = false">取消</el-button>
        <el-button type="primary" :loading="dialog.submitting" @click="open">开案</el-button>
      </template>
    </el-dialog>
  </div>
</template>

