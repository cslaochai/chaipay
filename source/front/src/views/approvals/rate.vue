<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import merchantApi from '@/api/merchant'
import { money, percent, statusText, statusType, time } from '@/lib/format'
import { hasPerm } from '@/lib/auth'

/**
 * 费率审批工作台：审批岗的独立入口。
 * 业务岗在商户详情里提交调价申请，这里只负责审；通过后新费率立即生效。
 */
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ status: 'PENDING', pageNum: 1, pageSize: 10 })

const canApprove = computed(() => hasPerm('merchant:rate:approve'))

async function load() {
  loading.value = true
  try {
    const data = await merchantApi.rateChanges({
      status: query.status || undefined,
      pageNum: query.pageNum,
      pageSize: query.pageSize
    })
    rows.value = data.list || []
    total.value = Number(data.total || 0)
  } finally {
    loading.value = false
  }
}

function changeStatus(value) {
  query.status = value
  query.pageNum = 1
  load()
}

async function approve(row) {
  const { value } = await ElMessageBox.prompt(
    `通过后「${row.merchantName}」费率立即切到 ${percent(row.afterRateBps / 10000)}，审核意见可空`,
    '审核通过',
    { confirmButtonText: '通过', cancelButtonText: '取消', inputPlaceholder: '审核意见（可空）', inputValue: '' }
  )
  await merchantApi.approveRateChange(row.changeNo, { remark: value || '' })
  ElMessage.success('已通过，新费率立即生效')
  await load()
}

async function reject(row) {
  const { value } = await ElMessageBox.prompt(
    `驳回后「${row.merchantName}」保持原费率 ${percent(row.beforeRateBps / 10000)}，请填写驳回原因`,
    '驳回申请',
    {
      confirmButtonText: '驳回',
      cancelButtonText: '取消',
      type: 'warning',
      inputPlaceholder: '驳回原因',
      inputValidator: v => (v && v.trim() ? true : '驳回原因必填')
    }
  )
  await merchantApi.rejectRateChange(row.changeNo, { remark: value.trim() })
  ElMessage.success('已驳回')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>费率审批</h2>
        <p class="sub">业务岗提交的调价申请在这里审；通过后新费率立即生效，驳回则维持原费率。</p>
      </div>
    </div>

    <el-card class="table-card" shadow="never">
      <div class="review-bar">
        <el-radio-group :model-value="query.status" size="small" @change="changeStatus">
          <el-radio-button value="PENDING">待审批</el-radio-button>
          <el-radio-button value="APPROVED">已通过</el-radio-button>
          <el-radio-button value="REJECTED">已驳回</el-radio-button>
          <el-radio-button value="">全部</el-radio-button>
        </el-radio-group>
        <span class="muted">共 {{ total }} 条</span>
      </div>

      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column class-name="font-mono" prop="changeNo" label="变更单号" width="170" />
        <el-table-column label="商户" min-width="210">
          <template #default="{ row }">
            {{ row.merchantName }}
            <div class="muted font-mono">{{ row.merchantNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="费率" width="180" align="right">
          <template #default="{ row }">
            <span class="muted">{{ percent(row.beforeRateBps / 10000) }}</span>
            <span> → </span>
            <span class="num">{{ percent(row.afterRateBps / 10000) }}</span>
            <div class="muted">
              {{ money(row.beforeFixedFeeMinor, row.currency) }} → {{ money(row.afterFixedFeeMinor, row.currency) }}
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="申请原因" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="申请 / 审核" width="200">
          <template #default="{ row }">
            <div>{{ row.requestedBy }}<span class="muted"> {{ time(row.requestedAt) }}</span></div>
            <div v-if="row.reviewedBy" class="muted">{{ row.reviewedBy }} {{ time(row.reviewedAt) }}</div>
            <div v-if="row.reviewRemark" class="muted ellipsis" :title="row.reviewRemark">{{ row.reviewRemark }}</div>
          </template>
        </el-table-column>
        <el-table-column fixed="right" label="操作" width="110">
          <template #default="{ row }">
            <template v-if="row.status === 'PENDING' && canApprove">
              <el-button link type="success" size="small" @click="approve(row)">通过</el-button>
              <el-button link type="danger" size="small" @click="reject(row)">驳回</el-button>
            </template>
            <span v-else class="muted">{{ row.status === 'PENDING' ? '只读' : '已处理' }}</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="list-footer">
        <el-pagination
          v-model:current-page="query.pageNum"
          :page-size="query.pageSize"
          :total="total"
          background
          layout="total, prev, pager, next"
          @current-change="load"
        />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.review-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 2px 2px 12px;
}
</style>