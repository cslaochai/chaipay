<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import mchApi from '@/api/mch'
import { amount, channelName, money, paymentMethodText, statusText, statusType, time } from '@/lib/format'

/**
 * 商户交易流水（只读）。
 *
 * 只查自己的单：查询条件里没有商户号，后端按令牌过滤。
 * 退款由商户自己的系统或运营台财务岗发起，这里只展示已退款金额和退款记录。
 */
const route = useRoute()
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)

const query = reactive({
  keyword: route.query.keyword || '',
  status: '',
  days: 30
})

const STATUS_OPTIONS = [
  { value: 'CAPTURED', label: '已收款' },
  { value: 'PARTIALLY_REFUNDED', label: '部分退款' },
  { value: 'REFUNDED', label: '已退款' },
  { value: 'AUTHORIZED', label: '已授权' },
  { value: 'PENDING_3DS', label: '待 3DS' },
  { value: 'FAILED', label: '失败' },
  { value: 'TIMEOUT_UNKNOWN', label: '超时未知' },
  { value: 'VOIDED', label: '已撤销' }
]

const paged = computed(() => rows.value)

async function load() {
  loading.value = true
  try {
    const res = await mchApi.paymentsPage({
      keyword: query.keyword || undefined,
      status: query.status || undefined,
      days: query.days,
      pageNum: page.value,
      pageSize: size.value
    })
    rows.value = res.list || []
    total.value = Number(res.total || 0)
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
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

function reset() {
  query.keyword = ''
  query.status = ''
  query.days = 30
  search()
}

/* ---------- 详情 ---------- */
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

async function openDetail(row) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await mchApi.payment(row.intentNo)
  } finally {
    detailLoading.value = false
  }
}

/* ---------- 退款记录在详情抽屉里看，页面不提供发起入口 ---------- */

onMounted(load)
</script>

<template>
  <div class="page mch-page">
    <div class="page-head">
      <div>
        <h2>交易流水</h2>
              </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" :model="query" @submit.prevent>
          <el-form-item label="单号">
            <el-input
              v-model="query.keyword"
              clearable
              placeholder="平台单号 / 商户订单号"
              style="width: 220px"
              @keyup.enter="search"
            />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="query.status" clearable placeholder="全部" style="width: 130px" @change="search">
              <el-option v-for="s in STATUS_OPTIONS" :key="s.value" :label="s.label" :value="s.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="时间">
            <el-select v-model="query.days" style="width: 120px" @change="search">
              <el-option :value="7" label="近 7 天" />
              <el-option :value="30" label="近 30 天" />
              <el-option :value="90" label="近 90 天" />
              <el-option :value="180" label="近半年" />
            </el-select>
          </el-form-item>
        </el-form>
        <div class="query-actions">
          <el-button @click="reset">重置</el-button>
          <el-button type="primary" :loading="loading" @click="search">查询</el-button>
        </div>
      </div>
    </el-card>

    <el-card class="table-card" shadow="never">
      <div class="card-head">
        <h3>交易流水</h3>
        <span class="hint">共 {{ total }} 笔</span>
      </div>
      <el-table v-loading="loading" :data="rows" stripe>
        <el-table-column label="交易时间" width="165">
          <template #default="{ row }"><span class="nowrap">{{ time(row.createdAt) }}</span></template>
        </el-table-column>
        <el-table-column label="商户订单号" min-width="115" show-overflow-tooltip>
          <template #default="{ row }"><span class="mono">{{ row.orderNo }}</span></template>
        </el-table-column>
        <el-table-column label="平台单号" min-width="125" show-overflow-tooltip>
          <template #default="{ row }"><span class="mono">{{ row.intentNo }}</span></template>
        </el-table-column>
        <el-table-column label="金额" width="115" align="right">
          <template #default="{ row }"><span class="nowrap">{{ money(row.amountMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="手续费" width="70" align="right">
          <template #default="{ row }">{{ amount(row.feeMinor, row.currency) }}</template>
        </el-table-column>
        <el-table-column label="结算金额" width="115" align="right">
          <template #default="{ row }"><span class="nowrap">{{ money(row.settleAmountMinor, row.settleCurrency) }}</span></template>
        </el-table-column>
        <el-table-column label="渠道" width="100" show-overflow-tooltip>
          <template #default="{ row }">{{ channelName(row.channelCode) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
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

    <!-- 详情 -->
    <el-drawer v-model="detailVisible" title="交易详情" size="680px">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="商户订单号">{{ detail.intent.orderNo }}</el-descriptions-item>
            <el-descriptions-item label="平台单号">{{ detail.intent.intentNo }}</el-descriptions-item>
            <el-descriptions-item label="交易金额">
              {{ money(detail.intent.amountMinor, detail.intent.currency) }}
            </el-descriptions-item>
            <el-descriptions-item label="已退款">
              {{ money(detail.intent.refundedAmountMinor, detail.intent.currency) }}
            </el-descriptions-item>
            <el-descriptions-item label="手续费">
              {{ money(detail.intent.feeMinor, detail.intent.currency) }}
            </el-descriptions-item>
            <el-descriptions-item label="结算金额">
              {{ money(detail.intent.settleAmountMinor, detail.intent.settleCurrency) }}
            </el-descriptions-item>
            <el-descriptions-item label="支付方式">{{ paymentMethodText(detail.intent.paymentMethod) }}</el-descriptions-item>
            <el-descriptions-item label="渠道">{{ channelName(detail.intent.channelCode) }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="statusType(detail.intent.status)" size="small">
                {{ statusText(detail.intent.status) }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ time(detail.intent.createdAt) }}</el-descriptions-item>
            <el-descriptions-item label="请款时间">{{ time(detail.intent.capturedAt) }}</el-descriptions-item>
            <el-descriptions-item label="失败原因">{{ detail.intent.failReason || '-' }}</el-descriptions-item>
          </el-descriptions>

          <h4 class="block-title">渠道尝试</h4>
          <el-table :data="detail.attempts" size="small" stripe>
            <el-table-column label="时间" width="150">
              <template #default="{ row }">{{ time(row.createdAt) }}</template>
            </el-table-column>
            <el-table-column label="渠道" min-width="130">
              <template #default="{ row }">{{ channelName(row.channelCode) }}</template>
            </el-table-column>
            <el-table-column label="结果" width="100">
              <template #default="{ row }">
                <el-tag :type="statusType(row.status)" size="small">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="返回码" width="110">
              <template #default="{ row }"><span class="mono">{{ row.declineCode || '-' }}</span></template>
            </el-table-column>
            <el-table-column label="说明" min-width="140">
              <template #default="{ row }">{{ row.message || '-' }}</template>
            </el-table-column>
          </el-table>

          <h4 class="block-title">退款记录</h4>
          <el-table :data="detail.refunds" size="small" stripe>
            <el-table-column label="退款单号" min-width="170">
              <template #default="{ row }"><span class="mono">{{ row.refundNo }}</span></template>
            </el-table-column>
            <el-table-column label="金额" width="130" align="right">
              <template #default="{ row }">{{ money(row.amountMinor, row.currency) }}</template>
            </el-table-column>
            <el-table-column label="时间" width="150">
              <template #default="{ row }">{{ time(row.createdAt) }}</template>
            </el-table-column>
            <el-table-column label="原因" min-width="120">
              <template #default="{ row }">{{ row.reason || '-' }}</template>
            </el-table-column>
          </el-table>
          <div v-if="!detail.refunds.length" class="empty">暂无退款</div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.mch-page {
  max-width: 1400px;
}

.nowrap {
  white-space: nowrap;
}

.block-title {
  margin: 20px 0 10px;
  font-size: 13.5px;
  font-weight: 600;
  color: #134b77;
}

.empty {
  padding: 20px;
  text-align: center;
  color: var(--his-muted);
  font-size: 12.5px;
}
</style>
