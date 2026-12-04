<script setup>
import { ref, onMounted } from 'vue'
import api from '@/api'
import { percent, statusType, time } from '@/lib/format'

const list = ref([])
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    list.value = await api.channels()
  } finally {
    loading.value = false
  }
}

async function toggleStatus(row) {
  await api.setChannelStatus(row.code, row.status === 'ACTIVE' ? 'DOWN' : 'ACTIVE')
  await load()
}

async function toggleCircuit(row) {
  await api.toggleCircuit(row.code, !row.circuitOpen)
  await load()
}

const strategies = [
  { name: 'BALANCED', desc: '均衡', auth: '45%', cost: '30%', priority: '25%' },
  { name: 'COST_FIRST', desc: '成本优先', auth: '15%', cost: '70%', priority: '15%' },
  { name: 'SUCCESS_RATE_FIRST', desc: '成功率优先', auth: '70%', cost: '15%', priority: '15%' },
  { name: 'PRIORITY_FIRST', desc: '优先级优先', auth: '15%', cost: '15%', priority: '70%' }
]

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>通道与路由</h2>
        <div class="sub">硬条件先过滤（状态、熔断、币种、国家、已失败通道），再按策略打分排序</div>
      </div>
      <div class="toolbar"><el-button :loading="loading" @click="load">刷新</el-button></div>
    </div>

    <div class="panel">
      <el-table v-loading="loading" :data="list" size="small">
        <el-table-column label="通道" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ row.name }}</div>
            <div class="cell-sub">{{ row.code }} · {{ row.type }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="supportedCurrencies" label="支持币种" min-width="180" show-overflow-tooltip />
        <el-table-column prop="supportedCountries" label="支持国家" min-width="140" show-overflow-tooltip />
        <el-table-column label="成本" width="90" align="right">
          <template #default="{ row }"><span class="num">{{ row.costBps }} bps</span></template>
        </el-table-column>
        <el-table-column label="成功率" width="100" align="right">
          <template #default="{ row }"><span class="num">{{ percent(row.authRate) }}</span></template>
        </el-table-column>
        <el-table-column prop="priority" label="优先级" width="80" align="center" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)">{{ row.status === 'ACTIVE' ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="熔断" width="90">
          <template #default="{ row }">
            <el-switch :model-value="row.circuitOpen" size="small" @change="toggleCircuit(row)" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="toggleStatus(row)">
              {{ row.status === 'ACTIVE' ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="hint">
        停用或熔断的通道不再进入候选。熔断用于渠道突发故障时快速止血，恢复后手动复位。
      </div>
    </div>

    <div class="panel">
      <div class="panel-title"><h3>路由策略权重</h3></div>
      <el-table :data="strategies" size="small">
        <el-table-column prop="name" label="策略" width="220" />
        <el-table-column prop="desc" label="含义" width="150" />
        <el-table-column prop="auth" label="成功率权重" align="right" />
        <el-table-column prop="cost" label="成本权重" align="right" />
        <el-table-column prop="priority" label="优先级权重" align="right" />
      </el-table>
      <div class="hint">
        评分 = 成功率 × 权重 + (1 - 成本/上限) × 权重 + (优先级/10) × 权重。候选与落选原因都会写进 attempt 的 routeReason，
        事后能回答“为什么当时走了这条通道”。
      </div>
    </div>
  </div>
</template>

<style scoped>
.cell-main {
  font-size: 13px;
}

.cell-sub {
  font-size: 11px;
  color: var(--muted);
  margin-top: 2px;
}
</style>

