<script setup>
import { onMounted, reactive, ref, computed } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import refundApi from '@/api/refund'
import { PAGE_SIZES } from '@/lib/pagination'
import { usePager } from '@/lib/usePager'
import { money, statusText, statusType, time } from '@/lib/format'

const router = useRouter()
const route = useRoute()
const loading = ref(false)
const list = ref([])
const filter = reactive({ merchantNo: '', status: '', refundNo: '', limit: 200 })

const succeeded = computed(() => list.value.filter(r => r.status === 'SUCCEEDED').length)
const failed = computed(() => list.value.filter(r => r.status === 'FAILED').length)

// 退款单号是客户端过滤：后端只按商户号/状态查
const filtered = computed(() => {
  const kw = filter.refundNo.trim().toUpperCase()
  return kw ? list.value.filter(r => (r.refundNo || '').toUpperCase().includes(kw)) : list.value
})

const { page, size, total, rows } = usePager(filtered)

async function load() {
  loading.value = true
  try {
    const params = { limit: filter.limit }
    if (filter.merchantNo) params.merchantNo = filter.merchantNo.trim()
    if (filter.status) params.status = filter.status
    list.value = await refundApi.list(params)
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function reset() {
  filter.merchantNo = ''
  filter.status = ''
  filter.refundNo = ''
  page.value = 1
  load()
}

function goPayment(row) {
  router.push({ path: '/payments', query: { intentNo: row.intentNo } })
}

onMounted(() => {
  if (route.query.merchantNo) filter.merchantNo = String(route.query.merchantNo)
  if (route.query.refundNo) filter.refundNo = String(route.query.refundNo)
  load()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>退款管理</h2>
      </div>
    </div>

    <div class="summary">
      <div class="s-item">
        <div class="lbl">当前列表笔数</div>
        <div class="val">{{ list.length }}</div>
      </div>
      <div class="s-item ok">
        <div class="lbl">退款成功</div>
        <div class="val">{{ succeeded }}</div>
      </div>
      <div class="s-item bad">
        <div class="lbl">退款失败</div>
        <div class="val">{{ failed }}</div>
      </div>
    </div>

    <el-card class="query-card mb-3" shadow="never">
      <div class="query-row">
        <el-form :inline="true" @submit.prevent>
          <el-form-item label="商户号">
            <el-input v-model="filter.merchantNo" clearable placeholder="可留空" style="width: 200px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="退款单号">
            <el-input v-model="filter.refundNo" clearable placeholder="RFN..." style="width: 190px" @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="filter.status" clearable placeholder="全部状态" style="width: 150px" @change="search">
              <el-option label="成功" value="SUCCEEDED" />
              <el-option label="失败" value="FAILED" />
              <el-option label="已创建" value="CREATED" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="search">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="query-actions">
          <el-button :loading="loading" @click="load">刷新</el-button>
        </div>
      </div>
    </el-card>

    <el-card class="table-card" shadow="never">
      <div class="card-head">
        <h3>退款单据</h3>
        <span class="hint">共 {{ total }} 条</span>
      </div>
      <el-table v-loading="loading" :data="rows" size="small" stripe>
        <el-table-column class-name="font-mono" prop="refundNo" label="退款单号" min-width="180" />
        <el-table-column label="原交易号" min-width="190">
          <template #default="{ row }">
            <el-button link type="primary" @click="goPayment(row)">{{ row.intentNo }}</el-button>
          </template>
        </el-table-column>
        <el-table-column prop="merchantNo" label="商户号" width="140" />
        <el-table-column label="退款金额" width="150" align="right">
          <template #default="{ row }"><span class="num">{{ money(row.amountMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="结算金额" width="150" align="right">
          <template #default="{ row }">
            <span class="num muted">{{ money(row.settleAmountMinor, row.currency) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="手续费冲回" width="130" align="right">
          <template #default="{ row }"><span class="num muted">{{ money(row.feeMinor, row.currency) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="退款原因" min-width="160" show-overflow-tooltip />
        <el-table-column label="发起时间" width="160">
          <template #default="{ row }"><span class="muted">{{ time(row.createdAt) }}</span></template>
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

.s-item.ok .val {
  color: var(--ok);
}

.s-item.bad .val {
  color: var(--bad);
}
</style>
