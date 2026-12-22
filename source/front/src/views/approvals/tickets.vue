<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import approvalApi from '@/api/approval'
import { money, time } from '@/lib/format'
import { auth, hasPerm } from '@/lib/auth'

/**
 * 审批待办：所有需要双人复核的动作都汇到这里。
 * 页面只负责审，业务动作由审批通过时的执行器去落地，审批与执行分离。
 */
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const query = reactive({ status: 'WAIT_APPROVAL', bizType: '' })
const stats = reactive({ waiting: 0, mineWaiting: 0, approved: 0, rejected: 0 })

const BIZ_TEXT = {
  REFUND: '代客退款',
  RESERVE_RELEASE: '保证金释放',
  MERCHANT_FREEZE: '商户冻结',
  MERCHANT_UNFREEZE: '商户解冻'
}

const STATUS_TEXT = {
  WAIT_APPROVAL: '待审批',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  CANCELED: '已撤回'
}

const STATUS_TYPE = {
  WAIT_APPROVAL: 'warning',
  APPROVED: 'success',
  REJECTED: 'danger',
  CANCELED: 'info'
}

/** 审批台门禁之外，还要按工单上的权限码判断能不能批这一类业务 */
const canApprove = computed(() => hasPerm('approval:approve') || hasPerm('risk:approve'))

const me = computed(() => auth.user?.username || '')

const waitingCount = computed(() => stats.waiting)
const mineWaiting = computed(() => stats.mineWaiting)

function canAct(row) {
  return row.status === 'WAIT_APPROVAL' && row.applicant !== me.value
    && hasPerm(row.approvePerm || 'approval:approve')
}

function canCancel(row) {
  return row.status === 'WAIT_APPROVAL' && row.applicant === me.value
}

/* ---------------- 列表 ---------------- */

async function load() {
  loading.value = true
  try {
    const params = { pageNum: page.value, pageSize: size.value }
    if (query.status) params.status = query.status
    if (query.bizType) params.bizType = query.bizType
    const res = await approvalApi.page(params)
    rows.value = res.list || []
    total.value = Number(res.total || 0)
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  try {
    const res = await approvalApi.stats()
    stats.waiting = Number(res.waiting || 0)
    stats.mineWaiting = Number(res.mineWaiting || 0)
    stats.approved = Number(res.approved || 0)
    stats.rejected = Number(res.rejected || 0)
  } catch {
    stats.waiting = 0
    stats.mineWaiting = 0
  }
}

function changePage(p) {
  page.value = p
  load()
}

function changeSize(s) {
  size.value = s
  page.value = 1
  load()
}

function changeStatus(value) {
  query.status = value
  page.value = 1
  load()
}

function changeBizType(value) {
  query.bizType = value
  page.value = 1
  load()
}

/* ---------------- 审批动作 ---------------- */

const detailOpen = ref(false)
const detail = ref(null)

function openDetail(row) {
  detail.value = row
  detailOpen.value = true
}

async function approve(row) {
  const { value } = await ElMessageBox.prompt(
    `通过后立即执行：${row.title}。审批意见可空`,
    '审批通过',
    { confirmButtonText: '通过', cancelButtonText: '再看看', inputPlaceholder: '如 金额与暂扣记录核对一致', inputValue: '' }
  )
  await approvalApi.approve(row.ticketNo, value || undefined)
  ElMessage.success('已通过，业务动作已执行')
  detailOpen.value = false
  await load()
  await loadStats()
}

async function reject(row) {
  const { value } = await ElMessageBox.prompt(
    `驳回后业务单据保持原样，${row.title} 不会执行。请填写驳回原因`,
    '驳回申请',
    {
      confirmButtonText: '驳回',
      cancelButtonText: '取消',
      type: 'warning',
      inputPlaceholder: '驳回原因',
      inputValidator: v => (v && v.trim() ? true : '驳回原因必填')
    }
  )
  await approvalApi.reject(row.ticketNo, value.trim())
  ElMessage.success('已驳回')
  detailOpen.value = false
  await load()
  await loadStats()
}

async function cancel(row) {
  await ElMessageBox.confirm('撤回后该申请作废，需要重新提交。', '撤回申请', {
    type: 'warning', confirmButtonText: '撤回', cancelButtonText: '取消'
  })
  await approvalApi.cancel(row.ticketNo)
  ElMessage.success('已撤回')
  detailOpen.value = false
  await load()
  await loadStats()
}

onMounted(() => {
  load()
  loadStats()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>审批待办</h2>
      </div>
    </div>

    <div class="summary">
      <div class="s-item warn">
        <div class="lbl">待审批</div>
        <div class="val">{{ waitingCount }}</div>
      </div>
      <div class="s-item">
        <div class="lbl">我提交的待批</div>
        <div class="val">{{ mineWaiting }}</div>
      </div>
      <div class="s-item">
        <div class="lbl">当前筛选</div>
        <div class="val small">{{ STATUS_TEXT[query.status] || '全部' }}</div>
      </div>
    </div>

    <el-card class="table-card" shadow="never">
      <div class="review-bar">
        <el-radio-group :model-value="query.status" size="small" @change="changeStatus">
          <el-radio-button value="WAIT_APPROVAL">待审批</el-radio-button>
          <el-radio-button value="APPROVED">已通过</el-radio-button>
          <el-radio-button value="REJECTED">已驳回</el-radio-button>
          <el-radio-button value="">全部</el-radio-button>
        </el-radio-group>
        <el-select :model-value="query.bizType" clearable placeholder="全部业务" size="small" style="width: 150px" @change="changeBizType">
          <el-option v-for="(label, key) in BIZ_TEXT" :key="key" :label="label" :value="key" />
        </el-select>
        <span class="muted">共 {{ total }} 条</span>
      </div>

      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column label="工单号" width="180">
          <template #default="{ row }"><span class="font-mono">{{ row.ticketNo }}</span></template>
        </el-table-column>
        <el-table-column label="业务" width="110">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ BIZ_TEXT[row.bizType] || row.bizType }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="事项" min-width="240">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">{{ row.title }}</el-button>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="140" align="right">
          <template #default="{ row }">
            <span v-if="row.amountMinor != null" class="num">{{ money(row.amountMinor, row.currency) }}</span>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="申请人" width="150">
          <template #default="{ row }">
            <div>{{ row.applicant }}</div>
            <div class="muted">{{ time(row.createdAt) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="STATUS_TYPE[row.status]">{{ STATUS_TEXT[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="审批人" width="150">
          <template #default="{ row }">
            <template v-if="row.approver">
              <div>{{ row.approver }}</div>
              <div class="muted">{{ time(row.approvedAt) }}</div>
            </template>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="120">
          <template #default="{ row }">
            <template v-if="canAct(row)">
              <el-button link type="success" size="small" @click="approve(row)">通过</el-button>
              <el-button link type="danger" size="small" @click="reject(row)">驳回</el-button>
            </template>
            <el-button v-else-if="canCancel(row)" link type="info" size="small" @click="cancel(row)">撤回</el-button>
            <span v-else class="muted">{{ row.status === 'WAIT_APPROVAL' ? '无审批权' : '已处理' }}</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="list-footer">
        <ListPager
          :current-page="page"
          :page-size="size"
          :total="total"
          @current-change="changePage"
          @size-change="changeSize"
        />
      </div>
    </el-card>

    <el-dialog v-model="detailOpen" title="审批工单" width="720px">
      <template v-if="detail">
        <div class="ticket-head">
          <div>
            <div class="ticket-title">{{ detail.title }}</div>
            <div class="muted font-mono">{{ detail.ticketNo }} · {{ BIZ_TEXT[detail.bizType] }} · {{ detail.bizNo }}</div>
          </div>
          <el-tag :type="STATUS_TYPE[detail.status]">{{ STATUS_TEXT[detail.status] }}</el-tag>
        </div>

        <el-steps :active="detail.status === 'WAIT_APPROVAL' ? 1 : 2" align-center finish-status="success" class="ticket-steps">
          <el-step title="提交申请" :description="`${detail.applicant} · ${time(detail.createdAt)}`" />
          <el-step
            title="审批"
            :description="detail.status === 'WAIT_APPROVAL' ? '等待审批' : `${detail.approver} · ${time(detail.approvedAt)}`"
          />
          <el-step title="执行" :description="detail.status === 'APPROVED' ? '已执行' : '通过后执行'" />
        </el-steps>

        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="业务类型">{{ BIZ_TEXT[detail.bizType] || detail.bizType }}</el-descriptions-item>
          <el-descriptions-item label="业务单号">
            <span class="font-mono">{{ detail.bizNo }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="涉及金额">
            <span v-if="detail.amountMinor != null" class="num">{{ money(detail.amountMinor, detail.currency) }}</span>
            <span v-else class="muted">-</span>
          </el-descriptions-item>
          <el-descriptions-item label="审批所需权限">
            <span class="font-mono">{{ detail.approvePerm || '-' }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="申请原因" :span="2">{{ detail.reason || '-' }}</el-descriptions-item>
          <el-descriptions-item label="审批意见" :span="2">
            {{ detail.approveRemark || '暂无' }}
          </el-descriptions-item>
        </el-descriptions>
      </template>
      <template #footer>
        <template v-if="detail && canAct(detail)">
          <el-button type="success" @click="approve(detail)">通过</el-button>
          <el-button type="danger" plain @click="reject(detail)">驳回</el-button>
        </template>
        <el-button v-else-if="detail && canCancel(detail)" @click="cancel(detail)">撤回</el-button>
        <el-button @click="detailOpen = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.summary {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  margin-bottom: 12px;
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
  margin-top: 4px;
  font-size: 22px;
  font-weight: 700;
  font-family: 'SF Mono', Consolas, monospace;
}

.s-item .val.small {
  font-size: 16px;
  font-weight: 600;
}

.s-item.warn .val {
  color: var(--warn);
}

.review-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 2px 2px 12px;
}

.review-bar .muted {
  margin-left: auto;
}

.ticket-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 12px;
}

.ticket-title {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 4px;
}

.ticket-steps {
  margin: 6px 0 18px;
}
</style>

