<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import mchApi from '@/api/mch'
import { hasPerm } from '@/lib/auth'
import { money, time } from '@/lib/format'

/**
 * 商户侧拒付与争议。
 *
 * 卡组织给商户的举证窗口只有几天，所以这一页按「截止时间」排序展示，
 * 到期的标红。举证走平台同一套拒付服务，商户填的说明直接进案件备注。
 */
const loading = ref(true)
const rows = ref([])
const evidence = ref({ open: false, saving: false, disputeNo: '', note: '' })

const canEvidence = computed(() => hasPerm('mch:dispute:evidence'))

const statusMap = {
  CHARGEBACK_OPENED: { text: '待举证', type: 'danger' },
  EVIDENCE_SUBMITTED: { text: '已举证', type: 'warning' },
  WON: { text: '判赢', type: 'success' },
  LOST: { text: '判负', type: 'info' },
  ACCEPTED: { text: '已接受', type: 'info' }
}

const reasonMap = {
  '10.4': '欺诈（未授权）',
  '10.5': '伪造交易',
  '13.1': '未收到货',
  '13.3': '货不对板',
  '13.6': '退款未到账',
  '13.7': '已取消交易',
  4855: '服务未提供',
  4837: '未授权交易',
  4863: '无法识别交易'
}

const openCount = computed(() => rows.value.filter(r => r.status === 'CHARGEBACK_OPENED').length)

async function load() {
  loading.value = true
  try {
    rows.value = await mchApi.disputes()
  } finally {
    loading.value = false
  }
}

onMounted(load)

function openEvidence(row) {
  evidence.value.disputeNo = row.disputeNo
  evidence.value.note = ''
  evidence.value.open = true
}

async function submitEvidence() {
  evidence.value.saving = true
  try {
    await mchApi.submitEvidence(evidence.value.disputeNo, evidence.value.note)
    ElMessage.success('举证已提交，等待卡组织裁决')
    evidence.value.open = false
    await load()
  } finally {
    evidence.value.saving = false
  }
}

async function accept(row) {
  await ElMessageBox.confirm(`接受拒付后 ${money(row.amountMinor, row.currency)} 不再申诉，确定继续？`, '接受拒付', { type: 'warning' })
  await mchApi.acceptDispute(row.disputeNo)
  ElMessage.success('已接受拒付')
  await load()
}

function overdue(row) {
  return row.status === 'CHARGEBACK_OPENED' && row.evidenceDeadline && new Date(row.evidenceDeadline) < new Date()
}
</script>

<template>
  <div v-loading="loading" class="page mch-page">
    <div class="page-head">
      <div>
        <h2>拒付与争议</h2>
        <p class="sub">开案即从待结算扣回本金与处理费；判赢本金退回，处理费不退。</p>
      </div>
      <div v-if="openCount" class="alert">有 {{ openCount }} 笔待举证</div>
    </div>

    <div class="panel">
      <el-table :data="rows" size="small" stripe>
        <el-table-column label="案件号" min-width="170">
          <template #default="{ row }"><span class="mono">{{ row.disputeNo }}</span></template>
        </el-table-column>
        <el-table-column label="交易单号" min-width="175">
          <template #default="{ row }"><span class="mono">{{ row.intentNo }}</span></template>
        </el-table-column>
        <el-table-column label="拒付金额" width="115" align="right">
          <template #default="{ row }">{{ money(row.amountMinor, row.currency) }}</template>
        </el-table-column>
        <el-table-column label="原因" width="115" show-overflow-tooltip>
          <template #default="{ row }">{{ reasonMap[row.reasonCode] || row.reasonCode }}</template>
        </el-table-column>
        <el-table-column label="状态" width="85">
          <template #default="{ row }">
            <el-tag :type="statusMap[row.status]?.type || 'info'" size="small">
              {{ statusMap[row.status]?.text || row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="举证截止" width="140">
          <template #default="{ row }">
            <span :class="{ overdue: overdue(row) }">{{ time(row.evidenceDeadline) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="90" show-overflow-tooltip>
          <template #default="{ row }">{{ row.note || '-' }}</template>
        </el-table-column>
        <el-table-column v-if="canEvidence" label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <template v-if="row.status === 'CHARGEBACK_OPENED'">
              <el-button link type="primary" size="small" @click="openEvidence(row)">举证</el-button>
              <el-button link type="danger" size="small" @click="accept(row)">接受</el-button>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!rows.length" class="empty">暂无拒付案件，保持当前的处理时效即可。</div>
    </div>

    <el-dialog v-model="evidence.open" title="提交举证" width="520px">
      <p class="muted tip">写清发货凭证、签收记录或沟通记录，平台会整理后提交卡组织。</p>
      <el-input v-model="evidence.note" type="textarea" :rows="5" maxlength="300" show-word-limit
                placeholder="例：2026-12-05 已顺丰发出，单号 SF123456789，客户本人签收" />
      <template #footer>
        <el-button @click="evidence.open = false">取消</el-button>
        <el-button type="primary" :loading="evidence.saving" @click="submitEvidence">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.mch-page {
  max-width: 1280px;
}

.alert {
  padding: 6px 14px;
  border-radius: 6px;
  background: #fff4e5;
  color: #b25e09;
  font-size: 13px;
}

.overdue {
  color: var(--his-bad);
  font-weight: 600;
}

.empty {
  padding: 24px;
  text-align: center;
  color: var(--his-muted);
  font-size: 13px;
}

.tip {
  margin: 0 0 10px;
  font-size: 12.5px;
}
</style>